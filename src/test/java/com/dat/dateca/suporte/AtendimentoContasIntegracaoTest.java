package com.dat.dateca.suporte;

import com.dat.dateca.auditoria.contracts.HistoricoSuporte;
import com.dat.dateca.domain.email.EmailService;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.infra.security.TokenService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * AR3. Sem {@code @Transactional}: cada requisição confirma ou reverte a própria transação, como em produção.
 * Grava no MySQL do perfil de teste e apaga os dados criados no fim de cada caso.
 */
@SpringBootTest
class AtendimentoContasIntegracaoTest {
    @MockitoBean EmailService email;
    @MockitoSpyBean HistoricoSuporte historico;
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate transacao;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;

    private MockMvc mvc;
    private final List<Long> criadas = new ArrayList<>();
    private User admin;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN, null);
    }

    @AfterEach
    void limpar() {
        reset(AopTestUtils.<HistoricoSuporte>getUltimateTargetObject(historico), email);
        for (long id : criadas) {
            db.update("delete from suporte_historico where alvo=? or autor=?", id, id);
            db.update("delete from security_token where user_id=?", id);
            db.update("delete from student where usuario_id=?", id);
            db.update("delete from professors where usuario_id=?", id);
            db.update("delete from usuarios where id=?", id);
        }
    }

    @Test
    void acoesConcorrentesComAMesmaRevisaoAlteramUmaVez() throws Exception {
        var aluno = conta(RoleEnum.STUDENT, "aluno@example.org");
        var inicio = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> respostas = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                respostas.add(executor.submit(() -> {
                    inicio.await();
                    return aplicar(aluno.getId(), "BLOQUEAR", 0, admin);
                }));
            }
            inicio.countDown();
            var status = new ArrayList<Integer>();
            for (var resposta : respostas) status.add(resposta.get());
            assertThat(status).containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(revisao(aluno.getId())).isEqualTo(1);
        assertThat(eventos(aluno.getId())).isEqualTo(1);
    }

    @Test
    void falhaNoHistoricoReverteOBloqueio() throws Exception {
        var aluno = conta(RoleEnum.STUDENT, "aluno@example.org");
        doThrow(new DataAccessResourceFailureException("indisponível"))
                .when(AopTestUtils.<HistoricoSuporte>getUltimateTargetObject(historico)).registrar(any());
        assertThat(aplicar(aluno.getId(), "BLOQUEAR", 0, admin)).isEqualTo(500);
        assertThat(db.queryForObject("select bloqueado from usuarios where id=?", Boolean.class, aluno.getId())).isFalse();
        assertThat(revisao(aluno.getId())).isZero();
        assertThat(eventos(aluno.getId())).isZero();
    }

    @Test
    void falhaNoEnvioReverteConviteETokenSemRegistrarHistorico() throws Exception {
        var professor = conta(RoleEnum.PROFESSOR, "prof@example.org");
        db.update("update usuarios set convite_pendente=true where id=?", professor.getId());
        doThrow(new IllegalStateException("SMTP")).when(email).sendSimpleMessage(anyString(), anyString(), anyString());
        assertThat(aplicar(professor.getId(), "CONVIDAR", 0, admin)).isEqualTo(502);
        assertThat(revisao(professor.getId())).isZero();
        assertThat(db.queryForObject("select count(*) from security_token where user_id=?", Long.class,
                professor.getId())).isZero();
        assertThat(eventos(professor.getId())).isZero();
    }

    @Test
    void administradorNaoAtendeOutraContaAdministrativaNemASi() throws Exception {
        var outro = conta(RoleEnum.ADMIN, null);
        assertThat(aplicar(outro.getId(), "REVOGAR", 0, admin)).isEqualTo(403);
        assertThat(aplicar(admin.getId(), "REVOGAR", 0, admin)).isEqualTo(403);
        assertThat(aplicar(Long.MAX_VALUE, "REVOGAR", 0, admin)).isEqualTo(403);
        assertThat(revisao(outro.getId())).isZero();
        assertThat(revisao(admin.getId())).isZero();
    }

    @Test
    void professorEAlunoNaoUsamNenhumaRotaDeContas() throws Exception {
        var aluno = conta(RoleEnum.STUDENT, "aluno@example.org");
        for (var papel : List.of(conta(RoleEnum.PROFESSOR, "prof@example.org"), aluno)) {
            String token = tokens.gerarToken(papel);
            assertThat(status(get("/contas"), token)).isEqualTo(403);
            assertThat(status(get("/contas/" + aluno.getId()), token)).isEqualTo(403);
            assertThat(aplicar(aluno.getId(), "BLOQUEAR", 0, papel)).isEqualTo(403);
        }
        assertThat(revisao(aluno.getId())).isZero();
    }

    @Test
    void fichaRegistraAutorEstadosECorrelacao() throws Exception {
        var aluno = conta(RoleEnum.STUDENT, "aluno@example.org");
        assertThat(aplicar(aluno.getId(), "BLOQUEAR", 0, admin)).isEqualTo(200);
        var ficha = mvc.perform(get("/contas/" + aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.gerarToken(admin))).andReturn().getResponse();
        assertThat(ficha.getStatus()).isEqualTo(200);
        assertThat(ficha.getContentAsString())
                .contains("\"situacao\":\"BLOQUEADA\"", "\"restricao\":\"Atendimento de teste\"",
                        "\"autor\":" + admin.getId(), "\"anterior\":\"Ativa · acesso 0\"",
                        "\"posterior\":\"Bloqueada · acesso 1\"", "\"email\":\"a***@example.org\"")
                .doesNotContain("aluno@example.org");
        assertThat(db.queryForObject("select correlacao from suporte_historico where alvo=?", String.class,
                aluno.getId())).isNotBlank();
        assertThat(status(get("/contas/" + Long.MAX_VALUE), tokens.gerarToken(admin))).isEqualTo(404);
    }

    private int aplicar(long alvo, String acao, long revisao, User autor) throws Exception {
        var pedido = """
                {"acao":"%s","motivo":"Atendimento de teste","confirmar":true,"revisao":%d}
                """.formatted(acao, revisao);
        return status(post("/contas/" + alvo).contentType(MediaType.APPLICATION_JSON).content(pedido),
                tokens.gerarToken(autor));
    }

    private int status(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder requisicao,
                       String token) throws Exception {
        return mvc.perform(requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getStatus();
    }

    private long revisao(long id) {
        return db.queryForObject("select revisao_acesso from usuarios where id=?", Long.class, id);
    }

    private long eventos(long id) {
        return db.queryForObject("select count(*) from suporte_historico where alvo=?", Long.class, id);
    }

    /** Conta confirmada no banco, com perfil acadêmico vinculado para aluno e professor. */
    private User conta(RoleEnum papel, String contato) {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        var conta = transacao.execute(status -> {
            var usuario = new User(null, String.valueOf(matricula), "senha-nao-usada", papel);
            em.persist(usuario);
            if (papel == RoleEnum.STUDENT) {
                var perfil = new Student(null, matricula, "Aluno " + matricula, null, contato, 1, 0);
                perfil.vincular(usuario.getId());
                em.persist(perfil);
            } else if (papel == RoleEnum.PROFESSOR) {
                var perfil = new Professor(new ProfessorCreate(matricula, "Docente", null, contato));
                perfil.vincular(usuario.getId());
                em.persist(perfil);
            }
            return usuario;
        });
        criadas.add(conta.getId());
        return conta;
    }
}
