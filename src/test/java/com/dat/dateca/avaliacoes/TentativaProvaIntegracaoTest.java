package com.dat.dateca.avaliacoes;

import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.infra.security.TokenService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * AR4. Tentativa pela API, sem {@code @Transactional}: cada requisição confirma a própria transação. Os listeners
 * de ProvaRespondidaEvent gravam desempenho, caderno, pontos e avisos; a limpeza apaga as linhas que referenciam
 * os alunos e as provas criados aqui.
 */
@SpringBootTest
class TentativaProvaIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate transacao;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;
    @Autowired ProvaService provas;

    private MockMvc mvc;
    private final List<Long> contas = new ArrayList<>();
    private final List<UUID> perfis = new ArrayList<>();
    private final List<UUID> provasCriadas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @AfterEach
    void limpar() {
        db.execute((ConnectionCallback<Void>) conexao -> {
            try (var sql = conexao.createStatement()) {
                sql.execute("set foreign_key_checks=0");
            }
            try {
                for (UUID prova : provasCriadas) {
                    apagar(conexao, "delete from prova_submissao_respostas where submissao_id in "
                            + "(select id from prova_submissao where prova_id=uuid_to_bin(?))", prova);
                    apagar(conexao, "delete from prova_tentativa_resposta where tentativa_id in "
                            + "(select id from prova_tentativa where prova_id=uuid_to_bin(?))", prova);
                    apagarPorColuna(conexao, "prova_id", prova);
                    apagar(conexao, "delete from prova where id=uuid_to_bin(?)", prova);
                }
                for (UUID perfil : perfis) {
                    for (String coluna : List.of("student_id", "aluno_id", "destinatario_id", "remetente_id")) {
                        apagarPorColuna(conexao, coluna, perfil);
                    }
                    apagar(conexao, "delete from student where id=uuid_to_bin(?)", perfil);
                }
                for (long conta : contas) {
                    try (var sql = conexao.prepareStatement("delete from professors where usuario_id=?")) {
                        sql.setLong(1, conta);
                        sql.executeUpdate();
                    }
                    try (var sql = conexao.prepareStatement("delete from usuarios where id=?")) {
                        sql.setLong(1, conta);
                        sql.executeUpdate();
                    }
                }
            } finally {
                try (var sql = conexao.createStatement()) {
                    sql.execute("set foreign_key_checks=1");
                }
            }
            return null;
        });
    }

    @Test
    void doisEnviosSimultaneosDoMesmoAlunoGravamUmaSubmissao() throws Exception {
        var aluno = aluno();
        UUID prova = prova(aluno.perfil(), false, null);
        var inicio = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> envios = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                envios.add(executor.submit(() -> {
                    inicio.await();
                    return responder(prova, aluno.token()).getStatus();
                }));
            }
            inicio.countDown();
            var status = new ArrayList<Integer>();
            for (var envio : envios) status.add(envio.get());
            assertThat(status).containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(db.queryForObject("select count(*) from prova_submissao where prova_id=uuid_to_bin(?)",
                Long.class, prova.toString())).isOne();
        assertThat(db.queryForObject("select count(*) from prova_tentativa where prova_id=uuid_to_bin(?) "
                + "and finalizada_em is not null", Long.class, prova.toString())).isOne();
    }

    @Test
    void modoProvaGuardaANotaELiberaOGabaritoDepoisDoEncerramento() throws Exception {
        var aluno = aluno();
        UUID prova = prova(aluno.perfil(), true, LocalDate.now(ClockConfig.FUSO));

        var envio = responder(prova, aluno.token());
        assertThat(envio.getStatus()).isEqualTo(200);
        assertThat(envio.getContentAsString()).contains("\"gabaritoDisponivel\":false", "\"pontuacao\":null",
                "\"acertos\":null", "\"gabarito\":[]");
        assertThat(db.queryForObject("select pontuacao from prova_submissao where prova_id=uuid_to_bin(?)",
                Integer.class, prova.toString())).isEqualTo(PointsEnum.EASY.getKey());

        transacao.executeWithoutResult(s -> em.createQuery("update Prova p set p.dataEncerramento = :ontem where p.id = :id")
                .setParameter("ontem", LocalDate.now(ClockConfig.FUSO).minusDays(1)).setParameter("id", prova)
                .executeUpdate());

        var resultado = mvc.perform(autenticado(get("/prova/" + prova + "/resultado"), aluno.token()))
                .andReturn().getResponse();
        assertThat(resultado.getStatus()).isEqualTo(200);
        assertThat(resultado.getContentAsString()).contains("\"gabaritoDisponivel\":true",
                "\"pontuacao\":" + PointsEnum.EASY.getKey(), "\"acertos\":1", "\"correta\":true", "\"correta\":false");
    }

    @Test
    void somenteOAlunoQueRespondeuConsultaOResultado() throws Exception {
        var aluno = aluno();
        var outro = aluno();
        UUID prova = prova(aluno.perfil(), false, null);
        String professor = professor();

        var negado = responder(prova, professor);
        assertThat(negado.getStatus()).isEqualTo(403);
        assertThat(negado.getContentAsString()).contains("Apenas alunos podem responder provas");
        assertThat(mvc.perform(autenticado(post("/prova/" + prova + "/iniciar"), professor))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        assertThat(responder(prova, aluno.token()).getStatus()).isEqualTo(200);
        var alheio = mvc.perform(autenticado(get("/prova/" + prova + "/resultado"), outro.token()))
                .andReturn().getResponse();
        assertThat(alheio.getStatus()).isEqualTo(404);
        assertThat(alheio.getContentAsString()).contains("Você ainda não respondeu esta prova");
        assertThat(mvc.perform(autenticado(get("/prova/" + UUID.randomUUID() + "/resultado"), aluno.token()))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    private record Aluno(UUID perfil, String token) {}

    private MockHttpServletResponse responder(UUID prova, String token) throws Exception {
        var questoes = db.queryForList("select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?) "
                + "order by ordem", String.class, prova.toString());
        String corpo = """
                {"respostas":[{"provaQuestaoId":"%s","respostaEscolhida":"A"},{"provaQuestaoId":"%s","respostaEscolhida":"B"}]}
                """.formatted(questoes.get(0), questoes.get(1));
        return mvc.perform(autenticado(post("/prova/" + prova + "/responder").contentType(MediaType.APPLICATION_JSON)
                .content(corpo), token)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder autenticado(MockHttpServletRequestBuilder requisicao, String token) {
        return requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    /** Prova pública de duas questões com gabarito A, criada por um aluno à parte. */
    private UUID prova(UUID respondente, boolean modoProva, LocalDate encerramento) {
        var criador = aluno();
        var questoes = List.of(new ProvaQuestaoForm("Q1", "a", "b", null, null, null, 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", null, null, null, 'A', null));
        var form = new ProvaForm("AR4 " + respondente, null, "Arquitetura", PointsEnum.EASY, null, questoes, null, null,
                encerramento, null, VisibilidadeProva.TODOS, null, null, modoProva);
        UUID id = transacao.execute(s -> provas.criar(form, em.find(Student.class, criador.perfil())).id());
        provasCriadas.add(id);
        return id;
    }

    private Aluno aluno() {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        var perfil = transacao.execute(s -> {
            var conta = new User(null, String.valueOf(matricula), "senha-nao-usada", RoleEnum.STUDENT);
            em.persist(conta);
            contas.add(conta.getId());
            var aluno = new Student(null, matricula, "Aluno " + matricula, null, null, 1, 0);
            aluno.vincular(conta);
            em.persist(aluno);
            return aluno;
        });
        perfis.add(perfil.getId());
        var conta = transacao.execute(s -> em.find(User.class, contas.getLast()));
        return new Aluno(perfil.getId(), tokens.gerarToken(conta));
    }

    private String professor() {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        var conta = transacao.execute(s -> {
            var usuario = new User(null, String.valueOf(matricula), "senha-nao-usada", RoleEnum.PROFESSOR);
            em.persist(usuario);
            var perfil = new Professor(new ProfessorCreate(matricula, "Docente", null, "ar4@example.org"));
            perfil.vincular(usuario);
            em.persist(perfil);
            return usuario;
        });
        contas.add(conta.getId());
        return tokens.gerarToken(conta);
    }

    private static void apagar(Connection conexao, String sql, UUID id) throws java.sql.SQLException {
        try (var comando = conexao.prepareStatement(sql)) {
            comando.setString(1, id.toString());
            comando.executeUpdate();
        }
    }

    /** Apaga de toda tabela do esquema com a coluna, guardada como binário ou como texto. */
    private static void apagarPorColuna(Connection conexao, String coluna, UUID id) throws java.sql.SQLException {
        var tabelas = new ArrayList<String[]>();
        try (var consulta = conexao.prepareStatement("select table_name, data_type from information_schema.columns "
                + "where table_schema=database() and column_name=?")) {
            consulta.setString(1, coluna);
            try (var linhas = consulta.executeQuery()) {
                while (linhas.next()) tabelas.add(new String[]{linhas.getString(1), linhas.getString(2)});
            }
        }
        for (String[] tabela : tabelas) {
            boolean binario = tabela[1].contains("binary");
            apagar(conexao, "delete from `" + tabela[0] + "` where `" + coluna + "`="
                    + (binario ? "uuid_to_bin(?)" : "?"), id);
        }
    }
}
