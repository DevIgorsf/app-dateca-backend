package com.dat.dateca.acesso;

import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.infra.security.TokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Planos sem pagamento e diagnóstico de acesso (M4). Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class AcessosIntegracaoTest {
    private static final String PROVAS = "$.recursos[?(@.recurso=='PROVA_COLEGAS')]";
    private static final String SIMULADOS = "$.recursos[?(@.recurso=='SIMULADO')]";

    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired StudentRepository alunos;
    @Autowired JdbcTemplate db;

    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
    private MockMvc mvc;
    private User admin;
    private User aluno;
    private Student perfil;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        aluno = conta(RoleEnum.STUDENT);
        long matricula = 980001000L + System.nanoTime() % 100000;
        perfil = alunos.saveAndFlush(new Student(new StudentCadastro(matricula, "Aluna " + matricula, "1", matricula + "@example.org")));
        db.update("update student set usuario_id=? where id=uuid_to_bin(?)", aluno.getId(), perfil.getId().toString());
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, "/acessos" + rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private String ler(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void provaDoAluno() {
        db.update("""
                insert into prova(id,criador_id,criada_em,publicada,gabarito_ao_final,versao,oficial)
                values (uuid_to_bin(uuid()),uuid_to_bin(?),?,false,false,1,false)
                """, perfil.getId().toString(), LocalDateTime.now());
    }

    /** Edita o plano mantendo os outros recursos sem limite. */
    private void limitar(long plano, Map<String, String> modos, boolean ativo) throws Exception {
        String lista = ler(pedir(admin, HttpMethod.GET, "/planos", null).andExpect(status().isOk()));
        Map<String, Object> atual = JsonPath.<List<Map<String, Object>>>read(lista, "$[?(@.id==" + plano + ")]").getFirst();
        List<Map<String, Object>> beneficios = JsonPath.read(lista, "$[?(@.id==" + plano + ")].beneficios[*]");
        String corpo = beneficios.stream().map(b -> {
            String[] modo = modos.getOrDefault((String) b.get("recurso"), "LIVRE").split(":");
            return "{\"recurso\":\"%s\",\"modo\":\"%s\",\"limite\":%s}".formatted(b.get("recurso"), modo[0], modo.length > 1 ? modo[1] : "null");
        }).reduce((a, b) -> a + "," + b).orElseThrow();
        pedir(admin, HttpMethod.PUT, "/planos/" + plano, """
                {"nome":"%s","descricao":"Teste","ativo":%s,"revisao":%s,"beneficios":[%s],"segmentos":[1]}
                """.formatted(atual.get("nome"), ativo, atual.get("revisao"), corpo)).andExpect(status().isOk());
    }

    @Test
    void administracaoMudaOLimiteSemNovaVersaoEExplicaOAcesso() throws Exception {
        for (int i = 0; i < 3; i++) provaDoAluno();
        pedir(admin, HttpMethod.GET, "/contas/" + aluno.getId(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.publico").value("ALUNO"))
                .andExpect(jsonPath("$.observacao").value(true))
                .andExpect(jsonPath(PROVAS + ".consumo").value(contains(3)))
                .andExpect(jsonPath(PROVAS + ".modo").value(contains("LIVRE")))
                .andExpect(jsonPath(PROVAS + ".origem.tipo").value(contains("GRATUITO")))
                .andExpect(jsonPath("$.segmentos[?(@.id==1)].nome").value(contains("Medicina")))
                .andExpect(jsonPath("$.concessoes").isEmpty());
        assertThat(db.queryForObject("select count(*) from conta_comercial where usuario_id=?", Integer.class, aluno.getId())).isOne();

        limitar(1, Map.of("PROVA_COLEGAS", "LIMITADO:2"), true);
        pedir(admin, HttpMethod.GET, "/contas/" + aluno.getId(), null)
                .andExpect(jsonPath(PROVAS + ".modo").value(contains("LIMITADO")))
                .andExpect(jsonPath(PROVAS + ".limite").value(contains(2)))
                .andExpect(jsonPath(PROVAS + ".excedido").value(contains(true)));
        pedir(admin, HttpMethod.GET, "/simulacao", null)
                .andExpect(jsonPath("$.linhas[?(@.recurso=='PROVA_COLEGAS')].acimaDoGratuito").value(contains(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.linhas[?(@.recurso=='PROVA_COLEGAS')].contas").value(contains(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.linhas[?(@.recurso=='PROVA_COLEGAS')].operacoesAcima").value(contains(greaterThanOrEqualTo(1))));
        pedir(admin, HttpMethod.GET, "/planos/1/historico", null)
                .andExpect(jsonPath("$[0].acao").value("EDITAR"))
                .andExpect(jsonPath("$[0].autor").value(admin.getId()))
                .andExpect(jsonPath("$[0].posterior").value(containsString("Provas e desafios criados: até 2 por mês")));

        // Em observação, o limite não impede a operação.
        provaDoAluno();
        pedir(aluno, HttpMethod.GET, "/me", null).andExpect(status().isOk())
                .andExpect(jsonPath(PROVAS + ".consumo").value(contains(4)))
                .andExpect(jsonPath("$.historico").isEmpty());
    }

    @Test
    void liberacaoManualTemPrazoMotivoEHistorico() throws Exception {
        String criado = ler(pedir(admin, HttpMethod.POST, "/planos", """
                {"publico":"ALUNO","nome":"Piloto %s","descricao":"Candidatos do piloto"}
                """.formatted(UUID.randomUUID().toString().substring(0, 8))).andExpect(status().isCreated()));
        int piloto = JsonPath.read(criado, "$.id");
        limitar(1, Map.of("SIMULADO", "BLOQUEADO"), true);
        limitar(piloto, Map.of(), true);

        String ate = hoje.plusDays(30).toString();
        String liberacao = "{\"plano\":%d,\"ate\":\"%s\",\"motivo\":\"Piloto de residência\"}";
        String ficha = ler(pedir(admin, HttpMethod.POST, "/contas/" + aluno.getId() + "/liberacoes", liberacao.formatted(piloto, ate))
                .andExpect(status().isOk())
                .andExpect(jsonPath(SIMULADOS + ".modo").value(contains("LIVRE")))
                .andExpect(jsonPath(SIMULADOS + ".modoGratuito").value(contains("BLOQUEADO")))
                .andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("MANUAL")))
                .andExpect(jsonPath(SIMULADOS + ".origem.fim").value(contains(
                        hoje.plusDays(31).atStartOfDay(ClockConfig.FUSO).toInstant().toString())))
                .andExpect(jsonPath("$.concessoes[0].situacao").value("VIGENTE"))
                .andExpect(jsonPath("$.concessoes[0].autor").value(admin.getId())));
        int concessao = JsonPath.read(ficha, "$.concessoes[0].id");

        var rota = "/contas/" + aluno.getId() + "/liberacoes";
        pedir(admin, HttpMethod.POST, rota, liberacao.formatted(piloto, ate)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Revogue a liberação atual")));
        pedir(admin, HttpMethod.POST, rota, liberacao.formatted(1, ate)).andExpect(status().isConflict());
        pedir(admin, HttpMethod.POST, rota, liberacao.formatted(4, ate)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("outro público")));
        pedir(admin, HttpMethod.POST, rota, liberacao.formatted(3, hoje.minusDays(1))).andExpect(status().isConflict());
        pedir(admin, HttpMethod.POST, rota, "{\"plano\":3,\"ate\":\"" + ate + "\",\"motivo\":\" \"}").andExpect(status().isBadRequest());

        pedir(aluno, HttpMethod.GET, "/me", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.concessoes[0].motivo").doesNotExist())
                .andExpect(jsonPath("$.concessoes[0].autor").doesNotExist())
                .andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("MANUAL")));

        pedir(admin, HttpMethod.POST, rota + "/" + concessao + "/revogar", "{\"motivo\":\"Saiu do piloto\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("GRATUITO")))
                .andExpect(jsonPath("$.concessoes[0].situacao").value("REVOGADA"))
                .andExpect(jsonPath("$.historico[*].acao").value(contains("REVOGAR", "LIBERAR")))
                .andExpect(jsonPath("$.historico[0].autor").value(admin.getId()));
        pedir(admin, HttpMethod.POST, rota + "/" + concessao + "/revogar", "{\"motivo\":\"De novo\"}").andExpect(status().isConflict());

        pedir(admin, HttpMethod.DELETE, "/planos/" + piloto, null).andExpect(status().isConflict());
        limitar(piloto, Map.of(), false);
        pedir(admin, HttpMethod.POST, rota, liberacao.formatted(piloto, ate)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("inativo")));
        pedir(admin, HttpMethod.PUT, "/planos/1", """
                {"nome":"Gratuito","descricao":"","ativo":false,"revisao":99,"beneficios":[],"segmentos":[1]}
                """).andExpect(status().isConflict());
    }

    @Test
    void cadaPublicoVeSoOProprioAcesso() throws Exception {
        User professor = conta(RoleEnum.PROFESSOR);
        pedir(professor, HttpMethod.GET, "/me", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.publico").value("PROFESSOR"))
                .andExpect(jsonPath("$.recursos[*].recurso").value(contains("PROVA_TURMA", "TURMA")));
        pedir(admin, HttpMethod.GET, "/me", null).andExpect(status().isForbidden());
        pedir(admin, HttpMethod.GET, "/contas/" + admin.getId(), null).andExpect(status().isConflict());
        pedir(admin, HttpMethod.GET, "/contas/0", null).andExpect(status().isNotFound());
        for (String rota : List.of("/planos", "/simulacao", "/contas/" + aluno.getId()))
            pedir(aluno, HttpMethod.GET, rota, null).andExpect(status().isForbidden());
        pedir(professor, HttpMethod.POST, "/planos", "{\"publico\":\"ALUNO\",\"nome\":\"X\"}").andExpect(status().isForbidden());
    }

    @Test
    void transicaoRepetidaNaoDuplicaContasEPreservaOUso() throws Exception {
        String migracao = Files.readString(Path.of("src/main/resources/db/migration/V32__planos_e_acessos.sql"));
        String bloco = migracao.substring(migracao.indexOf("-- transição:início"), migracao.indexOf("-- transição:fim"));
        var comandos = Arrays.stream(bloco.split(";")).map(c -> c.replaceAll("(?m)^--.*$", "").strip()).filter(c -> !c.isEmpty()).toList();
        assertThat(comandos).hasSize(2);
        for (int vez = 0; vez < 2; vez++) comandos.forEach(db::update);
        assertThat(db.queryForObject("select count(*) from conta_comercial where usuario_id=?", Integer.class, aluno.getId())).isOne();
        assertThat(db.queryForObject("select count(*) from concessao_acesso where usuario_id=? and tipo='LEGADO'", Integer.class, aluno.getId())).isOne();
        assertThat(db.queryForObject("select count(*) from conta_comercial where usuario_id=?", Integer.class, admin.getId())).isZero();

        limitar(1, Map.of("QUIZ", "BLOQUEADO"), true);
        String ficha = ler(pedir(admin, HttpMethod.GET, "/contas/" + aluno.getId(), null)
                .andExpect(jsonPath("$.recursos[?(@.recurso=='QUIZ')].modo").value(contains("LIVRE")))
                .andExpect(jsonPath("$.recursos[?(@.recurso=='QUIZ')].origem.tipo").value(contains("LEGADO")))
                .andExpect(jsonPath("$.recursos[?(@.recurso=='QUIZ')].origem.nome").value(contains("Transição")))
                .andExpect(jsonPath("$.concessoes[0].fim").doesNotExist()));
        int legado = JsonPath.read(ficha, "$.concessoes[0].id");
        pedir(admin, HttpMethod.POST, "/contas/" + aluno.getId() + "/liberacoes/" + legado + "/revogar", "{\"motivo\":\"Fim\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("aviso prévio")));
    }
}
