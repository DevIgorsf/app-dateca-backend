package com.dat.dateca.infra.security;

import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseForm;
import com.dat.dateca.domain.email.EmailService;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Regras de acesso do SecurityConfigurations, pelo caminho real: token JWT gerado pelo TokenService, filtro de
 * segurança e regras de URL. "Liberado" quer dizer que a requisição passou da segurança (nem 401 nem 403),
 * mesmo que o endpoint responda outro erro por falta de dados.
 */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class PermissoesIntegracaoTest {
    private static final int PROIBIDO = 403;

    @MockitoBean EmailService email;
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired StudentRepository alunos;
    @Autowired EntityManager em;

    private MockMvc mvc;
    private String admin;
    private String professor;
    private String aluno;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = token(RoleEnum.ADMIN);
        professor = token(RoleEnum.PROFESSOR);
        aluno = token(RoleEnum.STUDENT);
    }

    @Test
    void operacaoExigeAdminEMantemDadosDoNavegadorSeparados() throws Exception {
        assertThat(status(get("/operacao"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(get("/operacao"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get("/operacao"), null)).isEqualTo(PROIBIDO);
        var id = UUID.randomUUID();
        var sinal = """
                {"app":"ALUNO","etapa":"ENVIO","estado":"FALHA","operacao":"%s",
                 "requisicao":"%s","ms":120,"versao":"1.0.0"}
                """.formatted(id,id);
        assertThat(status(post("/operacao/eventos").contentType(MediaType.APPLICATION_JSON).content(sinal),null)).isEqualTo(204);
        assertThat(status(post("/operacao/eventos").contentType(MediaType.APPLICATION_JSON)
                .content(sinal.replace("ALUNO","API")),null)).isEqualTo(400);
        var painel=mvc.perform(get("/operacao?minutos=15&app=ALUNO").header("Authorization","Bearer "+admin)
                .header("X-Request-Id",id.toString())).andReturn().getResponse();
        assertThat(painel.getStatus()).isEqualTo(200);
        assertThat(painel.getHeader("X-Request-Id")).isEqualTo(id.toString());
        assertThat(painel.getContentAsString()).contains("ENVIO",id.toString()).doesNotContain(admin,"teste-coleta","PROFESSOR");
        assertThat(status(get("/operacao?minutos=0"),admin)).isEqualTo(400);
    }

    @Test
    void coletaExigeCredencialPropria() throws Exception {
        String rota = "/actuator/prometheus";
        assertThat(status(get(rota), null)).isEqualTo(PROIBIDO);
        assertThat(status(get(rota), admin)).isEqualTo(PROIBIDO);
        assertThat(status(get(rota).header("X-Dateca-Metrics", "errado"), null)).isEqualTo(PROIBIDO);
        assertThat(status(get(rota).header("X-Dateca-Metrics", "teste-coleta"), null)).isEqualTo(200);
    }

    @Test
    void paginacaoDaGestao() throws Exception {
        for (var rota : List.of("/aluno", "/materia", "/professor", "/questao", "/questao/banco")) {
            assertThat(status(get(rota).param("page", "0").param("size", "1"), professor)).as(rota)
                    .isEqualTo(List.of("/aluno", "/professor").contains(rota) ? PROIBIDO : 200);
            assertThat(status(get(rota).param("size", "101"), admin)).as(rota).isEqualTo(400);
            assertThat(status(get(rota).param("sort", "invalido,desc"), admin)).as(rota).isEqualTo(400);
            assertThat(status(get(rota).param("page", "0"), aluno)).as(rota).isEqualTo(PROIBIDO);
        }
        assertThat(status(get("/materia").param("sort", "professor.name,asc"), admin)).isEqualTo(200);
    }

    @Test
    void semTokenSoAcessaAsRotasPublicas() throws Exception {
        assertThat(status(get("/questao"), null)).isEqualTo(PROIBIDO);
        assertThat(status(get("/prova/admin"), null)).isEqualTo(PROIBIDO);
        assertThat(status(get("/actuator/health"), null)).isEqualTo(200);
        // Rotas abertas: o login funciona sem token e o cadastro chega à validação do controller.
        String login = String.valueOf(matricula());
        usuarios.save(new User(null, login, new BCryptPasswordEncoder().encode("senha-certa"), RoleEnum.STUDENT));
        String credenciais = "{\"login\":\"" + login + "\",\"password\":\"senha-certa\"}";
        assertThat(status(post("/login").contentType(MediaType.APPLICATION_JSON).content(credenciais), null)).isEqualTo(200);
        assertLiberado(status(post("/aluno/cadastrar").contentType(MediaType.APPLICATION_JSON).content("{}"), null));
    }

    @Test
    void tokenInvalidoNaoAutenticaNinguem() throws Exception {
        assertThat(status(get("/questao"), "token-adulterado")).isEqualTo(401);
        assertThat(status(get("/prova/admin"), admin + "x")).isEqualTo(401);
    }

    @Test
    void administracaoDeProvasEExclusivaDoAdmin() throws Exception {
        assertThat(status(get("/prova/admin"), admin)).isEqualTo(200);
        assertThat(status(get("/prova/admin"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get("/prova/admin"), aluno)).isEqualTo(PROIBIDO);
    }

    @Test
    void somenteLeituraDoRelatorioPassaPelaSegurancaParaProfessor() throws Exception {
        String base = "/prova/admin/" + UUID.randomUUID();
        assertLiberado(status(get(base + "/relatorio"), professor));
        assertLiberado(status(get(base + "/relatorio"), admin));
        assertThat(status(get(base + "/relatorio"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(get(base + "/relatorio"), null)).isEqualTo(PROIBIDO);
        for (String rota : List.of(base, base + "/ranking")) {
            assertThat(status(get(rota), professor)).as(rota).isEqualTo(PROIBIDO);
        }
        // P1: o editor de versões passa pela segurança para o professor; o serviço confere a autoria.
        assertLiberado(status(get(base + "/edicao"), professor));
        assertThat(status(get(base + "/edicao"), aluno)).isEqualTo(PROIBIDO);
    }

    @Test
    void desempenhoDaTurmaEBancoDeQuestoesSaoDeAdminEProfessor() throws Exception {
        for (String rota : List.of("/desempenho/turma/provas", "/questao/banco")) {
            assertThat(status(get(rota), admin)).as(rota).isEqualTo(200);
            assertThat(status(get(rota), professor)).as(rota).isEqualTo(200);
            assertThat(status(get(rota), aluno)).as(rota).isEqualTo(PROIBIDO);
        }
    }

    @Test
    void aulaAoVivoSeparaQuemConduzDeQuemResponde() throws Exception {
        String turma = "/turmas/" + UUID.randomUUID();
        assertThat(status(get("/ao-vivo"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get("/ao-vivo"), admin)).isEqualTo(PROIBIDO);
        assertLiberado(status(get("/ao-vivo"), aluno));
        // Para o professor, a turma de outro docente também é recusada: a conferência fica no teste da aula.
        for (String rota : List.of(turma + "/ao-vivo", turma + "/planilha")) {
            assertThat(status(get(rota), aluno)).as(rota).isEqualTo(PROIBIDO);
        }
        assertThat(status(post(turma + "/ao-vivo/encerrar"), aluno)).isEqualTo(PROIBIDO);
    }

    @Test
    void metaDaTurmaEDesafioRapidoSeparamProfessorEAluno() throws Exception {
        String turma = "/turmas/" + UUID.randomUUID();
        assertThat(status(get(turma + "/meta"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(put(turma + "/meta"), aluno)).isEqualTo(PROIBIDO);
        String daLiga = "/progresso/liga/meta?turma=" + UUID.randomUUID();
        assertThat(status(get(daLiga), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get(daLiga), admin)).isEqualTo(PROIBIDO);
        assertThat(status(post("/prova/desafio-rapido"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(post("/prova/desafio-rapido"), admin)).isEqualTo(PROIBIDO);
    }

    @Test
    void faculdadesSeparamAlunoDaAdministracao() throws Exception {
        for (String rota : List.of("/faculdades", "/aluno/faculdade", "/progresso/faculdades")) {
            assertThat(status(get(rota), professor)).as(rota).isEqualTo(PROIBIDO);
            assertThat(status(get(rota), admin)).as(rota).isEqualTo(PROIBIDO);
        }
        assertThat(status(put("/aluno/faculdade"), admin)).isEqualTo(PROIBIDO);
        assertLiberado(status(get("/faculdades"), aluno));
        assertThat(status(get("/faculdades/catalogo"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/faculdades/catalogo"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/faculdades/catalogo/1/aprovar"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(delete("/faculdades/catalogo/1"), professor)).isEqualTo(PROIBIDO);
        assertLiberado(status(get("/faculdades/catalogo"), admin));
    }

    @Test
    void dueloEDosAlunos() throws Exception {
        String duelo = "/duelos/" + UUID.randomUUID();
        for (String perfil : List.of(professor, admin)) {
            assertThat(status(get("/duelos/atual"), perfil)).isEqualTo(PROIBIDO);
            assertThat(status(post("/duelos"), perfil)).isEqualTo(PROIBIDO);
            assertThat(status(post(duelo + "/responder"), perfil)).isEqualTo(PROIBIDO);
        }
        assertLiberado(status(get("/duelos/atual"), aluno));
    }

    @Test
    void centralDeAvisosEDeTodosEOCelularSoDoAluno() throws Exception {
        for (String perfil : List.of(professor, admin, aluno)) {
            assertLiberado(status(get("/notificacoes"), perfil));
            assertLiberado(status(get("/notificacoes/nao-lidas/contagem"), perfil));
            assertLiberado(status(get("/notificacoes/preferencias"), perfil));
        }
        for (String perfil : List.of(professor, admin)) {
            assertThat(status(get("/notificacoes/push/chave"), perfil)).isEqualTo(PROIBIDO);
            assertThat(status(post("/notificacoes/push/inscricoes"), perfil)).isEqualTo(PROIBIDO);
        }
        assertLiberado(status(get("/notificacoes/push/chave"), aluno));
    }

    @Test
    void revisaoAtribuidaEDoProfessor() throws Exception {
        String aplicacao = "/turmas/" + UUID.randomUUID() + "/aplicacoes/" + UUID.randomUUID();
        assertThat(status(get(aplicacao + "/topicos"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post(aplicacao + "/revisao"), aluno)).isEqualTo(PROIBIDO);
    }

    @Test
    void soOAdminExcluiProfessorEMateria() throws Exception {
        var outroProfessor = new Professor(new ProfessorCreate(matricula(), "Outro", null, "outro@example.org"));
        em.persist(outroProfessor);
        var curso = new Course(new CourseForm(null, "C" + matricula(), "Curso", 1, List.of()));
        em.persist(curso);
        em.flush();

        assertThat(status(delete("/professor/" + outroProfessor.getId()), professor)).isEqualTo(PROIBIDO);
        assertThat(status(delete("/materia/" + curso.getId()), professor)).isEqualTo(PROIBIDO);
        assertThat(status(delete("/professor/" + outroProfessor.getId()), aluno)).isEqualTo(PROIBIDO);

        assertThat(status(delete("/professor/" + outroProfessor.getId()), admin)).isEqualTo(200);
        assertThat(status(delete("/materia/" + curso.getId()), admin)).isEqualTo(200);
    }

    @Test
    void alunoNaoUsaAGestaoDoPainel() throws Exception {
        String json = "{}";
        assertThat(status(post("/professor").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(put("/professor/1").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/materia").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(put("/materia/1").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/questao").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(put("/questao/1").contentType(MediaType.APPLICATION_JSON).content(json), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/questao/imagens"), aluno)).isEqualTo(PROIBIDO);
        for (String rota : List.of("/professor", "/professor/dados", "/materia", "/materia/dados",
                "/questao", "/questao/1", "/questao/dados", "/questao/resultados", "/aluno", "/aluno/dados")) {
            assertThat(status(get(rota), aluno)).as(rota).isEqualTo(PROIBIDO);
        }
    }

    @Test
    void alunoContinuaUsandoAsProprias() throws Exception {
        assertLiberado(status(get("/questao/aluno"), aluno));
        assertLiberado(status(post("/questao/answerQuestion/999999").contentType(MediaType.APPLICATION_JSON).content("{}"), aluno));
        for (String rota : List.of("/aluno/perfil", "/aluno/ranking", "/aluno/ranking-geral")) {
            assertLiberado(status(get(rota), aluno));
        }
        assertLiberado(status(post("/professor/updatePassword").contentType(MediaType.APPLICATION_JSON).content("{}"), aluno));
        assertThat(status(get("/aluno/perfil"), aluno)).isEqualTo(401);
    }

    @Test
    void professorEAdminUsamAGestao() throws Exception {
        for (String rota : List.of("/materia", "/professor")) {
            assertThat(status(post(rota), professor)).isEqualTo(PROIBIDO);
            assertThat(status(put(rota + "/1"), professor)).isEqualTo(PROIBIDO);
            assertLiberado(status(post(rota).contentType(MediaType.APPLICATION_JSON).content("{}"), admin));
        }
        for (String token : List.of(professor, admin)) {
            for (String rota : List.of("/materia", "/questao")) {
                // As listas podem vir 404 com o banco vazio; o que importa é a segurança deixar passar.
                assertThat(status(get(rota), token)).as(rota).isNotIn(401, PROIBIDO);
            }
        }
    }

    @Test
    void diretoriosSaoAdministrativosEORankingNaoExibeContatos() throws Exception {
        for (String rota : List.of("/aluno", "/aluno/dados", "/professor", "/professor/dados", "/professor/opcoes")) {
            assertThat(status(get(rota), professor)).as(rota).isEqualTo(PROIBIDO);
            assertThat(status(get(rota), admin)).as(rota).isEqualTo(200);
        }
        assertThat(status(get("/professor/1"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get("/professor/perfil"), professor)).isEqualTo(200);
        assertThat(status(get("/aluno/perfil"), professor)).isEqualTo(PROIBIDO);
        var json = mvc.perform(get("/aluno/ranking-geral").header("Authorization", "Bearer " + aluno))
                .andReturn().getResponse().getContentAsString();
        assertThat(json).contains("points", "name").doesNotContain("phone", "email", "registrationNumber", "usuarioId");
    }

    @Test
    void identidadeDoProfessorNaoMudaComAMatricula() {
        var numero = matricula();
        var conta = usuarios.save(new User(null, String.valueOf(numero), "hash", RoleEnum.PROFESSOR));
        var perfil = new Professor(new ProfessorCreate(numero, "Original", null, null));
        perfil.vincular(conta.getId());
        em.persist(perfil);
        perfil.updateProfessor(new com.dat.dateca.domain.professor.ProfessorUpdate(matricula(), null, null, null));
        em.persist(new Professor(new ProfessorCreate(numero, "Outro", null, null)));
        em.flush();
        assertThat(contexto.getBean(com.dat.dateca.domain.professor.ProfessorRepository.class)
                .findByUserLogin(conta.getLogin()).getId()).isEqualTo(perfil.getId());
    }

    @Test
    void soOAutorOuAdministradorModificaQuestaoAvulsa() throws Exception {
        long numero = matricula();
        var usuario = usuarios.save(new User(null, Long.toString(numero), "hash", RoleEnum.PROFESSOR));
        var autor = new Professor(new ProfessorCreate(numero, "Autor", null, null));
        autor.vincular(usuario.getId());
        em.persist(autor);
        var curso = new Course(new CourseForm(null, "C" + numero, "Curso", 1, List.of()));
        em.persist(curso);
        var questao = new com.dat.dateca.domain.question.QuestionMultipleChoice("Questão privada",
                com.dat.dateca.questoes.contracts.PointsEnum.EASY, curso, autor, 'A', "A", "B", "C", "D", "E");
        em.persist(questao);
        em.flush();
        String url = "/questao/" + questao.getId();
        assertThat(status(put(url).contentType(MediaType.APPLICATION_JSON).content("{}"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(delete(url), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get(url), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get(url), admin)).isEqualTo(200);
        assertThat(status(get(url), tokens.gerarToken(usuario))).isEqualTo(200);
        assertThat(status(delete(url), tokens.gerarToken(usuario))).isEqualTo(204);
    }

    @Test
    void edicaoComImagemExigeAutoriaEUsaAQuestaoDaUrl() throws Exception {
        long numero = matricula();
        var usuario = usuarios.save(new User(null, Long.toString(numero), "hash", RoleEnum.PROFESSOR));
        var autor = new Professor(new ProfessorCreate(numero, "Autor", null, null));
        autor.vincular(usuario.getId());
        em.persist(autor);
        var curso = new Course(new CourseForm(null, "C" + numero, "Curso", 1, List.of()));
        em.persist(curso);
        var alheia = new com.dat.dateca.domain.question.QuestionMultipleChoice("Alheia",
                com.dat.dateca.questoes.contracts.PointsEnum.EASY, curso, null, 'A', "A", "B", "C", "D", "E");
        var propria = new com.dat.dateca.domain.question.QuestionMultipleChoice("Própria",
                com.dat.dateca.questoes.contracts.PointsEnum.EASY, curso, autor, 'A', "A", "B", "C", "D", "E");
        em.persist(alheia);
        em.persist(propria);
        em.flush();
        String doAutor = tokens.gerarToken(usuario);

        assertThat(status(comImagem(alheia.getId(), alheia.getId(), curso), doAutor)).isEqualTo(PROIBIDO);
        assertThat(status(comImagem(propria.getId(), propria.getId(), curso), aluno)).isEqualTo(PROIBIDO);
        // O id do formulário, que o painel também envia, não escolhe a questão.
        assertThat(status(comImagem(alheia.getId(), propria.getId(), curso), doAutor)).isEqualTo(PROIBIDO);
        assertThat(alheia.getStatement()).isEqualTo("Alheia");
        assertThat(propria.getStatement()).isEqualTo("Própria");
        assertThat(alheia.getImages()).isEmpty();

        assertThat(status(comImagem(propria.getId(), alheia.getId(), curso), doAutor)).isEqualTo(200);
        assertThat(propria.getStatement()).isEqualTo("Editada");
        assertThat(propria.getImages()).hasSize(1);
        assertThat(alheia.getStatement()).isEqualTo("Alheia");
        assertThat(status(comImagem(alheia.getId(), alheia.getId(), curso), admin)).isEqualTo(200);
        assertThat(status(comImagem(999_999_999L, 999_999_999L, curso), admin)).isEqualTo(404);
    }

    private static AbstractMockHttpServletRequestBuilder<?> comImagem(long url, long formulario, Course curso) {
        var pedido = multipart(HttpMethod.PUT, "/questao/imagens/" + url)
                .file(new MockMultipartFile("imageFile", "figura.png", "image/png", new byte[]{1, 2, 3}));
        pedido.param("id", String.valueOf(formulario)).param("statement", "Editada").param("pointsEnum", "Fácil")
                .param("course", String.valueOf(curso.getId())).param("correctAnswer", "B");
        for (String letra : List.of("A", "B", "C", "D", "E")) pedido.param("alternative" + letra, letra);
        return pedido;
    }

    @Test
    void alunoNaoExcluiQuestao() throws Exception {
        assertThat(status(delete("/questao/999999"), aluno)).isEqualTo(PROIBIDO);
        assertLiberado(status(delete("/questao/999999"), professor));
        assertLiberado(status(delete("/questao/999999"), admin));
    }

    @Test
    void importacaoESoDaAdministracao() throws Exception {
        assertThat(status(get("/importacao/provas"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(post("/importacao/provas/" + UUID.randomUUID() + "/publicar"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(get("/exames"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(get("/exames/" + UUID.randomUUID()), professor)).isEqualTo(PROIBIDO);
        assertLiberado(status(get("/exames"), admin));
        assertThat(status(get("/importacao/provas/" + UUID.randomUUID() + "/rascunho"), null)).isEqualTo(PROIBIDO);
        String job = UUID.randomUUID().toString();
        for (String rota : List.of("", "/" + job, "/" + job + "/rascunho", "/" + job + "/original")) {
            assertThat(status(get("/importacao/provas" + rota), professor)).as(rota).isEqualTo(PROIBIDO);
        }
        for (String rota : List.of("/importacao/provas", "/importacao/provas/rascunhos", "/importacao/provas/" + job + "/publicar",
                "/questao/editorial/1/reutilizar/" + job)) {
            assertThat(status(post(rota), professor)).as(rota).isEqualTo(PROIBIDO);
        }
        assertThat(status(get("/importacao/professores"), professor)).isEqualTo(PROIBIDO);
        assertThat(status(put("/importacao/professores/" + job), professor)).isEqualTo(PROIBIDO);
        assertThat(status(get("/importacao/meus-rascunhos"), professor)).isEqualTo(200);
        assertThat(status(get("/importacao/meus-rascunhos"), aluno)).isEqualTo(PROIBIDO);
        assertThat(status(get("/importacao/professores"), admin)).isEqualTo(200);
        assertLiberado(status(get("/importacao/provas/" + job + "/rascunho"), admin));
    }

    @Autowired SessionService sessions;
    @Autowired SecurityTokenRepository credentials;

    @Test
    void renovacaoRotacionaELogoutRevoga() {
        var user = usuarios.save(new User(null, String.valueOf(matricula()), "hash", RoleEnum.STUDENT));
        var initial = sessions.login(user);
        var rotated = sessions.refresh(initial.refreshToken());
        assertThat(rotated.refreshToken()).isNotEqualTo(initial.refreshToken());
        sessions.logout(rotated.refreshToken());
        em.flush();
        assertThat(credentials.existsById(TokenService.digest(initial.refreshToken()))).isFalse();
        assertThat(credentials.existsById(TokenService.digest(rotated.refreshToken()))).isFalse();
    }

    @Test
    void redefinicaoInvalidaJwtEImpedeReuso() throws Exception {
        var user = usuarios.save(new User(null, String.valueOf(matricula()), "hash", RoleEnum.STUDENT));
        var jwt = tokens.gerarToken(user);
        credentials.save(new SecurityToken(TokenService.digest("unico"), user.getId(), "reset",
                TokenService.version(user), java.time.Instant.now().plusSeconds(900)));
        sessions.reset("unico", "uma-senha-segura");
        em.flush();
        assertThat(new BCryptPasswordEncoder().matches("uma-senha-segura", user.getPassword())).isTrue();
        assertThat(status(get("/login"), jwt)).isEqualTo(401);
        assertThat(credentials.existsById(TokenService.digest("unico"))).isFalse();
    }

    @Test
    void recuperacaoEnviaSomenteParaEmailCadastrado() {
        long id = matricula();
        var user = usuarios.save(new User(null, String.valueOf(id), "hash", RoleEnum.STUDENT));
        var perfil = new Student(null, id, "Teste", null, "aluno@example.org", 1, 0);
        perfil.vincular(user.getId());
        alunos.save(perfil);
        // Execução síncrona para usar os dados da transação de teste.
        SessionService target = org.springframework.test.util.AopTestUtils.getTargetObject(sessions);
        target.requestReset(user.getLogin());
        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(email).sendSimpleMessage(org.mockito.ArgumentMatchers.eq("aluno@example.org"),
                org.mockito.ArgumentMatchers.anyString(), body.capture());
        String value = body.getValue().split("#token=")[1].lines().findFirst().orElseThrow();
        assertThat(value).hasSize(43);
        sessions.reset(value, "uma-senha-segura");
        assertThat(new BCryptPasswordEncoder().matches("uma-senha-segura", user.getPassword())).isTrue();
    }

    @Test
    void tentativasPorRota() throws Exception {
        for (String path : List.of("/login", "/aluno/cadastrar")) {
            int limit = path.equals("/login") ? 10 : 5;
            for (int i = 0; i < limit; i++) {
                assertThat(status(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"), null))
                        .isNotEqualTo(429);
            }
            var response = mvc.perform(post(path)).andReturn().getResponse();
            assertThat(response.getStatus()).isEqualTo(429);
            assertThat(response.getHeader("Retry-After")).isNotBlank();
        }
    }

    @Test
    void suporteExigeAdminConfirmaJustificativaEInvalidaSessoes() throws Exception {
        var u=(User) usuarios.findByLogin(tokens.verify(aluno).getSubject());
        var sessao=sessions.login(u);
        em.flush();
        var url="/contas/"+u.getId();
        assertThat(status(get(url),professor)).isEqualTo(403);
        assertThat(status(get("/contas"),aluno)).isEqualTo(403);
        var busca=mvc.perform(get("/contas").param("busca",u.getLogin()).param("perfil","STUDENT")
                .header("Authorization","Bearer "+admin)).andReturn().getResponse();
        assertThat(busca.getStatus()).isEqualTo(200);
        assertThat(busca.getContentAsString()).contains("ATIVA").doesNotContain(u.getLogin(),"senha-nao-usada");
        String pedido="""
                {"acao":"BLOQUEAR","motivo":"Solicitação do titular","confirmar":true,"revisao":0}
                """;
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),professor)).isEqualTo(403);
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido.replace("true","false")),admin)).isEqualTo(400);
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),admin)).isEqualTo(200);
        assertThat(u.isAccountNonLocked()).isFalse();
        assertThat(status(get("/turmas/minhas"),aluno)).isEqualTo(401);
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON)
                .content(pedido.replace("BLOQUEAR","DESBLOQUEAR").replace(":0",":1")),admin)).isEqualTo(200);
        assertThat(u.isAccountNonLocked()).isTrue();
        assertThat(status(get("/turmas/minhas"),aluno)).isEqualTo(401);
        assertThat(status(get("/turmas/minhas"),tokens.gerarToken(u))).isEqualTo(200);
        var historico=mvc.perform(get(url).header("Authorization","Bearer "+admin)).andReturn().getResponse();
        assertThat(historico.getContentAsString()).contains("DESBLOQUEAR","correlacao","anterior","posterior");
        org.assertj.core.api.Assertions.assertThatThrownBy(()->sessions.refresh(sessao.refreshToken()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void suporteRevogaAcessoSemBloquearENaoAceitaAlteracaoDesatualizada() throws Exception {
        var u=(User) usuarios.findByLogin(tokens.verify(professor).getSubject());
        em.flush();
        String url="/contas/"+u.getId();
        String pedido="""
                {"acao":"REVOGAR","motivo":"Dispositivo perdido","confirmar":true,"revisao":0}
                """;
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),admin)).isEqualTo(200);
        assertThat(status(get("/professor/perfil"),professor)).isEqualTo(401);
        assertThat(status(get("/professor/perfil"),tokens.gerarToken(u))).isEqualTo(200);
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),admin)).isEqualTo(409);
    }

    @Test
    void suporteReenviaConviteSomenteAoPerfilVinculado() throws Exception {
        long numero=matricula();
        var u=usuarios.save(new User(null,Long.toString(numero),"hash",RoleEnum.PROFESSOR));
        u.setConvitePendente(true);
        em.flush();
        String url="/contas/"+u.getId();
        String pedido="""
                {"acao":"CONVIDAR","motivo":"Convite expirado","confirmar":true,"revisao":0}
                """;
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),admin)).isEqualTo(409);
        var perfil=new Professor(new ProfessorCreate(numero,"Professor",null,"prof@example.org"));
        perfil.vincular(u.getId());
        em.persist(perfil);
        em.flush();
        assertThat(status(post(url).contentType(MediaType.APPLICATION_JSON).content(pedido),admin)).isEqualTo(200);
        org.mockito.Mockito.verify(email).sendSimpleMessage(org.mockito.ArgumentMatchers.eq("prof@example.org"),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.contains("#token="));
    }

    private int status(AbstractMockHttpServletRequestBuilder<?> requisicao, String token) throws Exception {
        if (token != null) {
            requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(requisicao).andReturn().getResponse().getStatus();
    }

    private static void assertLiberado(int status) {
        assertThat(status).isNotIn(401, PROIBIDO);
    }

    /** Cria o usuário com o papel pedido (e o aluno correspondente, para STUDENT) e devolve um token válido. */
    private String token(RoleEnum papel) {
        long matricula = matricula();
        var usuario = usuarios.save(new User(null, String.valueOf(matricula), "senha-nao-usada", papel));
        if (papel == RoleEnum.STUDENT) {
            var perfil = new Student(null, matricula, "Aluno " + matricula, null, null, 1, 0);
            perfil.vincular(usuario.getId());
            alunos.save(perfil);
        } else if (papel == RoleEnum.PROFESSOR) {
            var perfil = new Professor(new ProfessorCreate(matricula, "Docente", null, "teste@example.org"));
            perfil.vincular(usuario.getId());
            em.persist(perfil);
        }
        return tokens.gerarToken(usuario);
    }

    private static long matricula() {
        return ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
    }
}
