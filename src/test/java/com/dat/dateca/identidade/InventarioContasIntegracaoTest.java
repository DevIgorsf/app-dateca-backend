package com.dat.dateca.identidade;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Executa scripts/inventario_contas.sql com contas regulares e com cada tipo de exceção. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class InventarioContasIntegracaoTest {
    @Autowired JdbcTemplate jdbc;

    private long matricula = ThreadLocalRandom.current().nextLong(10_000_000_000L, 90_000_000_000L);

    @Test
    void cadaContaTemUmDestinoEOsTotaisConferem() throws Exception {
        var destinosAntes = destinos();
        var orfaosAntes = orfaos();

        aluno();
        long convidado = conta(login(), "PROFESSOR");
        jdbc.update("update usuarios set convite_pendente = true where id = ?", convidado);
        professor(convidado, matricula);
        conta(login(), "ADMIN");
        conta(login(), null);
        conta(null, "STUDENT");
        conta(login(), "STUDENT");
        String repetido = login();
        conta(repetido, "PROFESSOR");
        conta(repetido, "PROFESSOR");
        professor(conta(login(), "ADMIN"), matricula);
        professor(conta(login(), "PROFESSOR"), matricula + 500);
        professor(conta(login(), "PROFESSOR"), matricula);
        professor(null, matricula);
        simulados(perfilDeAluno(null, ++matricula), 1, 0);

        var novos = new HashMap<>(destinos());
        destinosAntes.forEach((chave, total) -> novos.merge(chave, -total, Long::sum));
        novos.values().removeIf(total -> total == 0);
        assertThat(novos).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(
                Map.entry("STUDENT ALUNO_GRATUITO -", 1L),
                Map.entry("PROFESSOR PROFESSOR_GRATUITO -", 1L),
                Map.entry("ADMIN FORA_DO_CATALOGO -", 1L),
                Map.entry("SEM_PAPEL REVISAR_SEM_COBRANCA PAPEL_AUSENTE", 1L),
                Map.entry("STUDENT REVISAR_SEM_COBRANCA LOGIN_AUSENTE", 1L),
                Map.entry("STUDENT REVISAR_SEM_COBRANCA CONTA_SEM_PERFIL", 1L),
                Map.entry("PROFESSOR REVISAR_SEM_COBRANCA LOGIN_DUPLICADO", 2L),
                Map.entry("ADMIN REVISAR_SEM_COBRANCA PAPEL_DIVERGENTE", 1L),
                Map.entry("PROFESSOR REVISAR_SEM_COBRANCA MATRICULA_DIVERGENTE", 1L),
                Map.entry("PROFESSOR REVISAR_SEM_COBRANCA MATRICULA_DUPLICADA", 1L)));

        var classificadas = relatorio(1).stream()
                .collect(Collectors.groupingBy(l -> l.get("papel"), Collectors.summingLong(l -> numero(l, "contas"))));
        var contadas = relatorio(2).stream().filter(l -> numero(l, "contas") > 0)
                .collect(Collectors.toMap(l -> l.get("papel"), l -> numero(l, "contas")));
        assertThat(classificadas).isEqualTo(contadas);
        assertThat(orfaos().get("simulado") - orfaosAntes.getOrDefault("simulado", 0L)).isEqualTo(1);
    }

    @Test
    void medeOUsoRecenteDeCadaPerfil() throws Exception {
        jdbc.update("delete from simulado_questao");
        jdbc.update("delete from simulado");
        for (int quantidade : List.of(3, 1, 10, 2)) simulados(aluno(), quantidade, 5);
        simulados(aluno(), 4, 45);

        var linha = relatorio(3).stream().filter(l -> "SIMULADO_CRIADO".equals(l.get("operacao"))).toList().getFirst();

        assertThat(List.of(numero(linha, "total_historico"), numero(linha, "contas_historico"))).containsExactly(20L, 5L);
        assertThat(List.of(numero(linha, "total_30_dias"), numero(linha, "contas_30_dias"))).containsExactly(16L, 4L);
        assertThat(List.of(numero(linha, "mediana"), numero(linha, "p90"), numero(linha, "maximo")))
                .containsExactly(2L, 10L, 10L);
    }

    private Map<String, Long> destinos() throws Exception {
        return relatorio(1).stream().collect(Collectors.toMap(
                l -> l.get("papel") + " " + l.get("destino") + " " + l.get("motivo"), l -> numero(l, "contas")));
    }

    private Map<String, Long> orfaos() throws Exception {
        return relatorio(4).stream().collect(Collectors.toMap(l -> (String) l.get("origem"), l -> numero(l, "registros")));
    }

    /** O controle de transação do script fica de fora: a transação do teste desfaz os dados criados aqui. */
    private List<Map<String, Object>> relatorio(int numero) throws Exception {
        String script = Files.readString(Path.of("scripts/inventario_contas.sql")).replaceAll("(?m)^\\s*--.*$", "");
        assertThat(script).contains("START TRANSACTION READ ONLY;");
        var consultas = Arrays.stream(script.split(";")).map(String::strip)
                .filter(c -> c.startsWith("SELECT") || c.startsWith("WITH")).toList();
        assertThat(consultas).hasSize(4);
        return jdbc.queryForList(consultas.get(numero - 1));
    }

    private static long numero(Map<String, Object> linha, String coluna) {
        return ((Number) linha.get(coluna)).longValue();
    }

    private String login() {
        return Long.toString(++matricula);
    }

    private long conta(String login, String papel) {
        jdbc.update("insert into usuarios (login, password, roles) values (?, 'hash', ?)", login, papel);
        return jdbc.queryForObject("select last_insert_id()", Long.class);
    }

    private void professor(Long conta, long registro) {
        jdbc.update("insert into professors (name, registration_number, usuario_id) values ('Docente', ?, ?)", registro, conta);
    }

    private String aluno() {
        long conta = conta(login(), "STUDENT");
        return perfilDeAluno(conta, matricula);
    }

    private String perfilDeAluno(Long conta, long registro) {
        String id = UUID.randomUUID().toString();
        jdbc.update("insert into student (id, name, points, semester, registration_number, usuario_id) values (uuid_to_bin(?), 'Aluno', 0, 1, ?, ?)",
                id, registro, conta);
        return id;
    }

    private void simulados(String aluno, int quantidade, int diasAtras) {
        for (int i = 0; i < quantidade; i++) {
            jdbc.update("insert into simulado (id, student_id, criado_em, envio_automatico) values (uuid_to_bin(uuid()), uuid_to_bin(?), utc_timestamp(6) - interval ? day, false)",
                    aluno, diasAtras);
        }
    }
}
