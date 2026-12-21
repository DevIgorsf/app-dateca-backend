package com.dat.dateca.avaliacoes;

import com.dat.dateca.avaliacoes.contracts.ProvaRespondidaEvent;
import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** AR6. Duas turmas de docentes diferentes, pela API e com commit real em cada requisição. */
@SpringBootTest
class TurmasIsoladasIntegracaoTest extends CenarioHttp {
    @Autowired ApplicationEventPublisher eventos;

    @Test
    void docenteEAlunoDeUmaTurmaNaoVeemNemAlteramAOutra() throws Exception {
        var docenteA = docente();
        var docenteB = docente();
        var ana = aluno();
        var bia = aluno();
        UUID turmaA = turma(docenteA, "A", ana);
        UUID turmaB = turma(docenteB, "B", bia);
        UUID provaA = publicar(docenteA, turmaA, "Prova A", ana);
        UUID provaB = publicar(docenteB, turmaB, "Prova B", bia);
        var antes = estado(turmaA, provaA);

        // O outro docente não consulta, não edita e não aplica nada à turma A.
        String a = "/turmas/" + turmaA;
        for (var pedido : List.of(get(a), put(a + "/arquivo?arquivada=true"),
                json(post(a + "/convite"), "{\"validade\":\"" + hoje().plusDays(5) + "\"}"), delete(a + "/convite"),
                delete(a + "/alunos/" + ana.perfil()),
                json(post(a + "/aplicacoes"), corpo(docenteB, "Invasora", ana)),
                post(a + "/aplicacoes/" + provaA + "/alunos/" + bia.perfil()),
                delete(a + "/aplicacoes/" + provaA + "/alunos/" + ana.perfil()),
                // A prova é da turma A, mesmo quando o docente parte da própria turma.
                post("/turmas/" + turmaB + "/aplicacoes/" + provaA + "/alunos/" + bia.perfil()),
                delete("/turmas/" + turmaB + "/aplicacoes/" + provaA + "/alunos/" + ana.perfil()),
                get("/prova/admin/" + provaA + "/relatorio"), get("/prova/admin/" + provaA + "/impressao"),
                get("/desempenho/turma/topicos?provaId=" + provaA))) {
            assertThat(chamar(pedido, docenteB.token()).getStatus()).isEqualTo(403);
        }
        assertThat(ids(chamar(get("/turmas"), docenteB.token()), "$[*].id")).containsExactly(turmaB.toString());
        assertThat(ids(chamar(get("/desempenho/turma/provas"), docenteB.token()), "$[*].id"))
                .contains(provaB.toString()).doesNotContain(provaA.toString());

        // O dono também não convoca quem não é da turma.
        var estranha = chamar(post(a + "/aplicacoes/" + provaA + "/alunos/" + bia.perfil()), docenteA.token());
        assertThat(estranha.getStatus()).isEqualTo(400);
        assertThat(estranha.getContentAsString()).contains("Aluno fora da turma.");

        // A aluna da turma B só enxerga a prova dela.
        for (var pedido : List.of(get("/prova/" + provaA + "/questoes/aluno"), post("/prova/" + provaA + "/iniciar"),
                json(post("/prova/" + provaA + "/responder"), "{\"respostas\":[]}"),
                get("/prova/" + provaA + "/ranking"), get(a), get("/turmas"))) {
            assertThat(chamar(pedido, bia.token()).getStatus()).isEqualTo(403);
        }
        var painel = chamar(get("/turmas/minhas"), bia.token());
        assertThat(ids(painel, "$.turmas[*].id")).containsExactly(turmaB.toString());
        assertThat(ids(painel, "$.provas[*].provaId")).containsExactly(provaB.toString());
        assertThat(ids(painel, "$.provas[*].turma")).containsExactly("Turma B");
        assertThat(ids(chamar(get("/prova/publicas"), bia.token()), "$[*].id"))
                .contains(provaB.toString()).doesNotContain(provaA.toString());
        assertThat(avisos(bia)).containsExactly(Map.entry("ABERTA:" + provaB, 1L));

        assertThat(estado(turmaA, provaA)).as("nenhuma recusa alterou a turma A").isEqualTo(antes);
        var detalhe = chamar(get(a), docenteA.token());
        assertThat(ids(detalhe, "$.alunos[*].id")).containsExactly(ana.perfil().toString());
        assertThat(ids(detalhe, "$.aplicacoes[*].participantes[*].id")).containsExactly(ana.perfil().toString());
        assertThat(ids(detalhe, "$.aplicacoes[*].participantes[*].situacao")).containsExactly("CONVOCADO");
    }

    @Test
    void envioRepetidoOuReprocessadoContaUmaVezEmTodosOsModulos() throws Exception {
        var docente = docente();
        var ana = aluno();
        var bia = aluno();
        amizade(ana, bia);
        UUID turma = turma(docente, "A", ana, bia);
        UUID prova = publicar(docente, turma, "Prova A", ana, bia);
        assertThat(responder(prova, bia, "ABB").getStatus()).isEqualTo(200);

        var inicio = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(4);
        var status = new ArrayList<Integer>();
        try {
            List<Future<Integer>> envios = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                envios.add(executor.submit(() -> {
                    inicio.await();
                    return responder(prova, ana, "AAB").getStatus();
                }));
            }
            inicio.countDown();
            for (var envio : envios) status.add(envio.get());
        } finally {
            executor.shutdownNow();
        }
        assertThat(status).containsExactlyInAnyOrder(200, 409, 409, 409);

        var depois = consequencias(prova, ana, bia);
        assertThat(depois).as("uma entrega, uma linha por questão, um erro no caderno e um aviso por fato")
                .containsEntry("entregas", 1L).containsEntry("pontuacao", 2L * PointsEnum.EASY.getKey())
                .containsEntry("desempenho", 3L).containsEntry("acertos", 2L)
                .containsEntry("caderno", 1L).containsEntry("erros", 1L)
                .containsEntry("avisosDeSuperacao", 2L);
        assertThat(ids(chamar(get("/progresso/ranking-semanal"), ana.token()), "$.linhas[*].acertos"))
                .containsExactly("2", "1");

        // O mesmo fato entregue de novo, como numa repetição do processamento.
        var submissao = UUID.fromString(db.queryForObject("select bin_to_uuid(id) from prova_submissao "
                + "where prova_id=uuid_to_bin(?) and student_id=uuid_to_bin(?)", String.class, prova.toString(),
                ana.perfil().toString()));
        for (int i = 0; i < 2; i++) {
            transacao.executeWithoutResult(s ->
                    eventos.publishEvent(new ProvaRespondidaEvent(submissao, prova, ana.perfil())));
        }
        assertThat(consequencias(prova, ana, bia)).isEqualTo(depois);
    }

    private Map<String, Long> consequencias(UUID prova, Aluno aluno, Aluno amiga) {
        var r = new TreeMap<String, Long>();
        String daProva = " where prova_id=uuid_to_bin(?) and student_id=uuid_to_bin(?)";
        r.put("entregas", contar("select count(*) from prova_submissao" + daProva, prova, aluno.perfil()));
        r.put("pontuacao", contar("select sum(pontuacao) from prova_submissao" + daProva, prova, aluno.perfil()));
        r.put("desempenho", contar("select count(*) from desempenho_questao" + daProva, prova, aluno.perfil()));
        r.put("acertos", contar("select sum(acertou) from desempenho_questao" + daProva, prova, aluno.perfil()));
        r.put("caderno", contar("select count(*) from caderno_item where student_id=uuid_to_bin(?)", aluno.perfil()));
        r.put("erros", contar("select sum(erros) from caderno_item where student_id=uuid_to_bin(?)", aluno.perfil()));
        r.put("conquistas", contar("select count(*) from conquista_aluno where student_id=uuid_to_bin(?)", aluno.perfil()));
        r.put("avisosDeSuperacao", contar("select count(*) from notificacao where destinatario_id=uuid_to_bin(?) "
                + "and tipo like 'AMIGO_SUPEROU%'", amiga.perfil()));
        return r;
    }

    private long contar(String sql, UUID... ids) {
        return db.queryForObject(sql, Long.class, (Object[]) java.util.Arrays.stream(ids).map(UUID::toString)
                .toArray(String[]::new));
    }

    private Map<String, Object> estado(UUID turma, UUID prova) {
        var estado = new TreeMap<String, Object>();
        estado.put("turma", db.queryForMap("select nome,ativa,convite,validade from turma where id=?", turma.toString()));
        estado.put("matriculas", db.queryForList("select bin_to_uuid(aluno_id) a,ativa from turma_matricula "
                + "where turma_id=?", turma.toString()));
        estado.put("aplicacoes", db.queryForList("select bin_to_uuid(prova_id) from turma_aplicacao where turma_id=?",
                String.class, turma.toString()));
        estado.put("convocados", db.queryForList("select bin_to_uuid(aluno_id) a,dispensado_em from turma_convocacao "
                + "where prova_id=uuid_to_bin(?)", prova.toString()));
        estado.put("tentativas", contar("select count(*) from prova_tentativa where prova_id=uuid_to_bin(?)", prova));
        estado.put("entregas", contar("select count(*) from prova_submissao where prova_id=uuid_to_bin(?)", prova));
        return estado;
    }

    private Map<String, Long> avisos(Aluno aluno) {
        return db.queryForList("select chave_dedup from notificacao where destinatario_id=uuid_to_bin(?)", String.class,
                aluno.perfil().toString()).stream().collect(Collectors.groupingBy(c -> c, Collectors.counting()));
    }

    /** Cria a turma pela API e matricula os alunos pelo convite. */
    private UUID turma(Docente docente, String nome, Aluno... alunos) throws Exception {
        var criada = chamar(json(post("/turmas"), "{\"nome\":\"Turma " + nome
                + "\",\"disciplina\":\"Redes\",\"periodo\":\"2026/2\"}"), docente.token());
        assertThat(criada.getStatus()).isEqualTo(200);
        UUID id = UUID.fromString(JsonPath.read(criada.getContentAsString(), "$.id"));
        turmasCriadas.add(id);
        assertThat(chamar(json(post("/turmas/" + id + "/convite"), "{\"validade\":\"" + hoje() + "\"}"),
                docente.token()).getStatus()).isEqualTo(200);
        String convite = JsonPath.read(chamar(get("/turmas/" + id), docente.token()).getContentAsString(),
                "$.turma.convite");
        for (var aluno : alunos) {
            assertThat(chamar(json(post("/turmas/entrar"), "{\"codigo\":\"" + convite + "\"}"), aluno.token())
                    .getStatus()).isEqualTo(200);
        }
        return id;
    }

    private UUID publicar(Docente docente, UUID turma, String titulo, Aluno... alunos) throws Exception {
        var resposta = chamar(json(post("/turmas/" + turma + "/aplicacoes"), corpo(docente, titulo, alunos)),
                docente.token());
        assertThat(resposta.getStatus()).as(resposta.getContentAsString()).isEqualTo(200);
        UUID id = UUID.fromString(JsonPath.read(resposta.getContentAsString(), "$.id"));
        provasCriadas.add(id);
        return id;
    }

    /** Três questões de um rascunho do próprio docente, todas com gabarito A. */
    private String corpo(Docente docente, String titulo, Aluno... alunos) {
        var questoes = transacao.execute(s -> {
            var form = new ProvaForm("Banco AR6", null, "Redes", PointsEnum.EASY, null, IntStream.range(0, 3)
                    .mapToObj(i -> new ProvaQuestaoForm(titulo + " Q" + i, "a", "b", null, null, null, 'A', null)).toList(),
                    null, null, null, null, VisibilidadeProva.TODOS, null);
            var banco = new Prova(form, UUID.randomUUID(), false);
            banco.registrarImportador(docente.conta());
            em.persist(banco);
            em.flush();
            provasCriadas.add(banco.getId());
            return banco.getQuestoes().stream().map(q -> "{\"origem\":\"PROVA\",\"id\":\"" + q.getId() + "\"}")
                    .collect(Collectors.joining(","));
        });
        String destinatarios = java.util.Arrays.stream(alunos).map(a -> "\"" + a.perfil() + "\"")
                .collect(Collectors.joining(","));
        return """
                {"prova":{"titulo":"%s","disciplina":"Redes","dificuldade":"Fácil","gabaritoAoFinal":false,
                "embaralharAlternativas":false,"questoes":[%s]},"destinatarios":[%s]}
                """.formatted(titulo, questoes, destinatarios);
    }

    private MockHttpServletResponse responder(UUID prova, Aluno aluno, String letras) throws Exception {
        var questoes = db.queryForList("select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?) "
                + "order by ordem", String.class, prova.toString());
        String respostas = IntStream.range(0, letras.length()).mapToObj(i -> "{\"provaQuestaoId\":\"" + questoes.get(i)
                + "\",\"respostaEscolhida\":\"" + letras.charAt(i) + "\"}").collect(Collectors.joining(","));
        return chamar(json(post("/prova/" + prova + "/responder"), "{\"respostas\":[" + respostas + "]}"), aluno.token());
    }

    private void amizade(Aluno de, Aluno para) {
        transacao.executeWithoutResult(s -> {
            var amizade = new Friendship(de.perfil(), para.perfil());
            amizade.accept();
            em.persist(amizade);
        });
    }

    private MockHttpServletResponse chamar(MockHttpServletRequestBuilder pedido, String token) throws Exception {
        return mvc.perform(autenticado(pedido, token)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder pedido, String corpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private static List<String> ids(MockHttpServletResponse resposta, String caminho) throws Exception {
        assertThat(resposta.getStatus()).isEqualTo(200);
        return JsonPath.<List<Object>>read(resposta.getContentAsString(), caminho).stream().map(String::valueOf).toList();
    }

    private static LocalDate hoje() {
        return LocalDate.now(ClockConfig.FUSO);
    }
}
