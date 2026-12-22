package com.dat.dateca.questoes;

import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseForm;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.question.QuestionMultipleChoice;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.importacao.application.dto.UpdateAlternativeDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateQuestionDraftCommand;
import com.dat.dateca.infra.security.TokenService;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** O que a administração importa serve a todos. O que professores e alunos criam fica com o autor. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class BancoOficialIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired JdbcTemplate db;
    @Autowired ImportJobApplicationService importacao;
    @Autowired EntityManager em;

    private static long numero = 860000000L;
    private final String marca = "M" + UUID.randomUUID().toString().replace("-", "");
    private MockMvc mvc;
    private User admin;
    private User autor;
    private User colega;
    private User aluno;

    private record Publicada(String prova, String questao) {}

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        autor = conta(RoleEnum.PROFESSOR);
        colega = conta(RoleEnum.PROFESSOR);
        aluno = conta(RoleEnum.STUDENT);
    }

    private User conta(RoleEnum papel) {
        long matricula = ++numero;
        var conta = new User(null, String.valueOf(matricula), "hash", papel);
        em.persist(conta);
        if (papel == RoleEnum.STUDENT) {
            var perfil = new Student(null, matricula, "Aluno", null, null, 1, 0);
            perfil.vincular(conta.getId());
            em.persist(perfil);
        }
        return conta;
    }

    private String pedir(User conta, int esperado, HttpMethod metodo, String rota, String corpo) throws Exception {
        em.flush();
        em.clear();
        var pedido = request(metodo, rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        var resposta = mvc.perform(pedido).andReturn().getResponse();
        String texto = resposta.getContentAsString(StandardCharsets.UTF_8);
        assertThat(resposta.getStatus()).as(rota + " " + texto).isEqualTo(esperado);
        return texto;
    }

    private Publicada importar(User importador) throws Exception {
        String rota = "/importacao/provas/" + JsonPath.read(
                pedir(importador, 200, HttpMethod.POST, "/importacao/provas/rascunhos?title=Prova", null), "$.importJobId");
        pedir(importador, 200, HttpMethod.PUT, rota + "/rascunho", """
                {"title":"Prova","questions":[{"number":1,"statement":"%s","annulled":false,"needsReview":false,
                 "correctAlternativeLabel":"A","alternatives":[{"label":"A","text":"Sim"},{"label":"B","text":"Não"}]}]}""".formatted(marca));
        String prova = JsonPath.read(pedir(importador, 200, HttpMethod.POST, rota + "/publicar", "{\"paraAlunos\":true}"), "$.provaId");
        return publicada(prova);
    }

    /** Prova que o professor importou antes de a importação passar a ser da administração. */
    private Publicada importadaPor(User professor) {
        UUID job = importacao.createDraft("Prova", null, professor.getId()).importJobId();
        importacao.updateDraft(job, new UpdateExamDraftCommand("Prova", null, null, null, null, List.of(
                new UpdateQuestionDraftCommand(null, 1, marca, false, 'A', null, List.of(
                        new UpdateAlternativeDraftCommand('A', "Sim"), new UpdateAlternativeDraftCommand('B', "Não"))))));
        return publicada(importacao.publish(job, professor.getId(), true).provaId().toString());
    }

    private Publicada publicada(String prova) {
        em.flush();
        return new Publicada(prova, db.queryForObject(
                "select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?)", String.class, prova));
    }

    private Publicada digitar(User conta) throws Exception {
        return publicada(JsonPath.read(pedir(conta, 201, HttpMethod.POST, "/prova", """
                {"titulo":"Digitada","disciplina":"Digitada","dificuldade":"Fácil","visibilidade":"AMIGOS","questoes":[
                 {"statement":"%s","alternativeA":"Sim","alternativeB":"Não","alternativeC":"3","alternativeD":"4","alternativeE":"5","correctAnswer":"A"}]}""".formatted(marca)), "$.id"));
    }

    private String avulsa(User dono) {
        var perfil = new Professor(new ProfessorCreate(++numero, "Docente", null, null));
        perfil.vincular(dono.getId());
        em.persist(perfil);
        var curso = new Course(new CourseForm(null, marca.substring(0, 20), "Redes", 1, List.of()));
        em.persist(curso);
        var questao = new QuestionMultipleChoice(marca, PointsEnum.EASY, curso, perfil, 'A', "Sim", "Não", null, null, null);
        em.persist(questao);
        em.flush();
        return questao.getId().toString();
    }

    private List<String> busca(User conta, String acervo) throws Exception {
        return JsonPath.read(pedir(conta, 200, HttpMethod.GET, "/questao/banco?busca=" + marca + "&acervo=" + acervo, null), "$.content[*].id");
    }

    private void montar(User conta, int esperado, String origem, String questao) throws Exception {
        pedir(conta, esperado, HttpMethod.POST, "/prova/montar", """
                {"titulo":"Montada","disciplina":"Redes","dificuldade":"Fácil","gabaritoAoFinal":false,
                 "embaralharAlternativas":false,"questoes":[{"origem":"%s","id":"%s"}]}""".formatted(origem, questao));
    }

    private void responderQuiz(int esperado, String questao) throws Exception {
        pedir(aluno, esperado, HttpMethod.POST, "/questao/answerQuestion/" + questao, "{\"correctAnswer\":\"A\"}");
    }

    private void encerrar(String prova) {
        db.update("update prova set data_encerramento=? where id=uuid_to_bin(?)", LocalDate.now().minusDays(3), prova);
    }

    /** Segmento novo, que nasce em rascunho. */
    private int moverParaRascunho(String prova) throws Exception {
        int segmento = JsonPath.read(pedir(admin, 201, HttpMethod.POST, "/segmentos",
                "{\"nome\":\"%s\",\"ordem\":9}".formatted(marca)), "$.id");
        pedir(admin, 204, HttpMethod.PUT, "/prova/admin/" + prova + "/segmento", "{\"segmentoId\":" + segmento + "}");
        return segmento;
    }

    @Test
    void cadaProfessorEncontraOBancoOficialEAsPropriasQuestoes() throws Exception {
        var oficial = importar(admin);
        var importada = importadaPor(autor);
        String avulsa = avulsa(autor);
        var doAluno = digitar(aluno);

        assertThat(busca(colega, "")).containsExactly(oficial.questao());
        assertThat(busca(autor, "")).containsExactlyInAnyOrder(oficial.questao(), importada.questao(), avulsa);
        assertThat(busca(autor, "OFICIAL")).containsExactly(oficial.questao());
        assertThat(busca(autor, "PROPRIA")).containsExactlyInAnyOrder(importada.questao(), avulsa);
        assertThat(busca(admin, "")).containsExactlyInAnyOrder(oficial.questao(), importada.questao(), avulsa, doAluno.questao());
        pedir(colega, 400, HttpMethod.GET, "/questao/banco?acervo=OUTRO", null);

        String linha = pedir(autor, 200, HttpMethod.GET, "/questao/banco?acervo=OFICIAL&busca=" + marca, null);
        assertThat(JsonPath.<Boolean>read(linha, "$.content[0].oficial")).isTrue();
        assertThat(JsonPath.<Boolean>read(linha, "$.content[0].editavel")).isFalse();
    }

    @Test
    void enderecoDiretoNaoRevelaQuestaoDeOutroAutor() throws Exception {
        String avulsa = avulsa(autor);
        pedir(colega, 403, HttpMethod.GET, "/questao/" + avulsa, null);
        pedir(autor, 200, HttpMethod.GET, "/questao/" + avulsa, null);
        assertThat(JsonPath.<List<?>>read(pedir(colega, 200, HttpMethod.GET, "/questao?size=100", null), "$.content")).isEmpty();
        assertThat(JsonPath.<List<?>>read(pedir(autor, 200, HttpMethod.GET, "/questao?size=100", null), "$.content")).hasSize(1);
    }

    @Test
    void professorMontaProvaComOBancoOficialMasNaoOAltera() throws Exception {
        var oficial = importar(admin);
        var importada = importadaPor(autor);
        String avulsa = avulsa(autor);

        montar(colega, 201, "PROVA", oficial.questao());
        montar(colega, 403, "PROVA", importada.questao());
        montar(colega, 403, "AVULSA", avulsa);
        montar(autor, 201, "PROVA", importada.questao());
        montar(autor, 201, "AVULSA", avulsa);

        String ficha = "{\"ids\":[\"%s\"],\"ficha\":{\"disciplina\":\"Outra\",\"especialidade\":\"\",\"assunto\":\"\"},\"lote\":false}";
        pedir(colega, 403, HttpMethod.PUT, "/questao/editorial", ficha.formatted(oficial.questao()));
        pedir(autor, 200, HttpMethod.PUT, "/questao/editorial", ficha.formatted(importada.questao()));
        pedir(admin, 200, HttpMethod.PUT, "/questao/editorial", ficha.formatted(oficial.questao()));
    }

    @Test
    void relatosDoBancoOficialVaoParaAAdministracao() throws Exception {
        var oficial = importar(admin);
        responderQuiz(200, oficial.questao());
        pedir(aluno, 200, HttpMethod.POST, "/questao/editorial/" + oficial.questao() + "/relatar",
                "{\"motivo\":\"Gabarito\",\"descricao\":\"Conferir\"}");
        pedir(aluno, 400, HttpMethod.POST, "/questao/editorial/" + avulsa(autor) + "/relatar",
                "{\"motivo\":\"Gabarito\",\"descricao\":\"Conferir\"}");
        String fila = "/questao/editorial/revisoes?estado=ABERTA";
        assertThat(pedir(admin, 200, HttpMethod.GET, fila, null)).contains(oficial.questao());
        assertThat(pedir(colega, 200, HttpMethod.GET, fila, null)).doesNotContain(oficial.questao());
    }

    @Test
    void quizESimuladoUsamSoOBancoOficial() throws Exception {
        int antes = disponiveis("");
        var oficial = importar(admin);
        var importada = importadaPor(autor);
        var doAluno = digitar(aluno);
        assertThat(disponiveis("")).isEqualTo(antes + 1);
        responderQuiz(200, oficial.questao());
        for (String questao : List.of(importada.questao(), doAluno.questao(), avulsa(autor))) responderQuiz(404, questao);
        String sorteada = JsonPath.read(pedir(aluno, 200, HttpMethod.GET, "/questao/aluno", null), "$.id").toString();
        assertThat(db.queryForObject("""
                select p.oficial from prova p join prova_questao q on q.prova_id=p.id where q.id=uuid_to_bin(?)
                """, Boolean.class, sorteada)).isTrue();
    }

    private int disponiveis(String filtros) throws Exception {
        return JsonPath.read(pedir(aluno, 200, HttpMethod.GET, "/simulado/opcoes?" + filtros, null), "$.questoesDisponiveis");
    }

    @Test
    void novaVersaoMantemAClassificacaoEOHistoricoNosFiltrosDoSimulado() throws Exception {
        var primeira = importar(admin);
        pedir(admin, 200, HttpMethod.PUT, "/questao/editorial", """
                {"ids":["%s"],"ficha":{"disciplina":"Clínica","especialidade":"%s","assunto":""},"lote":false}
                """.formatted(primeira.questao(), marca));
        responderQuiz(200, primeira.questao());

        String edicao = "/prova/admin/" + primeira.prova() + "/edicao";
        String questao = JsonPath.read(pedir(admin, 200, HttpMethod.GET, edicao, null), "$.draft.questions[0].id");
        pedir(admin, 200, HttpMethod.PUT, edicao + "?aplicar=true", """
                {"title":"Prova","institution":"Banca A","year":2025,"questions":[{"id":"%s","number":1,"statement":"Nova",
                 "annulled":false,"needsReview":false,"correctAlternativeLabel":"A",
                 "alternatives":[{"label":"A","text":"Sim"},{"label":"B","text":"Não"}]}]}""".formatted(questao));

        String filtro = "disciplina=Clínica&banca=banca a&ano=2025&especialidade=" + marca;
        assertThat(disponiveis(filtro)).isOne();
        assertThat(disponiveis(filtro + "&situacao=NAO_RESPONDIDAS")).isZero();
        assertThat(disponiveis("especialidade=" + marca + "&ano=2024")).isZero();
        String opcoes = pedir(aluno, 200, HttpMethod.GET, "/simulado/opcoes?situacao=&ano=&especialidade=" + marca, null);
        assertThat(JsonPath.<List<String>>read(opcoes, "$.bancas[*].nome")).containsExactly("Banca A");
        assertThat(JsonPath.<List<String>>read(opcoes, "$.anos[*].nome")).containsExactly("2025");
        String simulado = pedir(aluno, 201, HttpMethod.POST, "/simulado", """
                {"especialidade":"%s","banca":"Banca A","ano":2025,"quantidade":100}""".formatted(marca));
        assertThat(JsonPath.<List<String>>read(simulado, "$.filtros")).containsExactly(marca, "Banca A", "2025");
    }

    @Test
    void questaoDeAvaliacaoDaTurmaNaoVazaPeloTreino() throws Exception {
        var oficial = importar(admin);
        pedir(admin, 200, HttpMethod.PUT, "/questao/editorial", """
                {"ids":["%s"],"ficha":{"disciplina":"Clínica","especialidade":"%s","assunto":""},"lote":false}
                """.formatted(oficial.questao(), marca));
        String filtro = "especialidade=" + marca;
        String simulado = "/simulado/" + JsonPath.read(pedir(aluno, 201, HttpMethod.POST, "/simulado",
                "{\"especialidade\":\"%s\",\"quantidade\":5}".formatted(marca)), "$.id");
        montar(colega, 201, "PROVA", oficial.questao());
        assertThat(disponiveis(filtro)).as("prova pública que o aluno não começou").isOne();

        String prova = db.queryForObject("select bin_to_uuid(id) from prova where usuario_importador_id=? and titulo='Montada'",
                String.class, colega.getId());
        String turma = UUID.randomUUID().toString();
        db.update("insert into turma(id,docente_id,nome,disciplina,periodo) values(?,?,'T','D','P')", turma, colega.getId());
        db.update("insert into turma_aplicacao(prova_id,turma_id) values(uuid_to_bin(?),?)", prova, turma);
        db.update("""
                insert into turma_convocacao(prova_id,aluno_id,incluido_por)
                select uuid_to_bin(?),id,? from student where usuario_id=?
                """, prova, colega.getId(), aluno.getId());

        assertThat(disponiveis(filtro)).isZero();
        responderQuiz(404, oficial.questao());
        String corrigido = pedir(aluno, 200, HttpMethod.POST, simulado + "/finalizar",
                "{\"respostas\":[{\"provaQuestaoId\":\"%s\",\"respostaEscolhida\":\"B\"}]}".formatted(oficial.questao()));
        assertThat(JsonPath.<Boolean>read(corrigido, "$.questoes[0].gabaritoRetido")).isTrue();
        assertThat(JsonPath.<Object>read(corrigido, "$.questoes[0].correctAnswer")).isNull();
        assertThat(JsonPath.<Object>read(corrigido, "$.questoes[0].correta")).isNull();

        encerrar(prova);
        assertThat(disponiveis(filtro + "&situacao=ERRADAS")).isOne();
        assertThat(JsonPath.<String>read(pedir(aluno, 200, HttpMethod.GET, simulado, null), "$.questoes[0].correctAnswer")).isEqualTo("A");
    }

    @Test
    void novaVersaoContinuaNoBancoOficial() throws Exception {
        var primeira = importar(admin);
        String edicao = pedir(admin, 200, HttpMethod.PUT, "/prova/admin/" + primeira.prova() + "/edicao?aplicar=true", """
                {"title":"Prova","questions":[{"number":1,"statement":"%s nova","annulled":false,"needsReview":false,
                 "correctAlternativeLabel":"A","alternatives":[{"label":"A","text":"Sim"},{"label":"B","text":"Não"}]}]}""".formatted(marca));
        var segunda = publicada(JsonPath.read(edicao, "$.provaId"));
        assertThat(busca(colega, "OFICIAL")).containsExactly(segunda.questao());
        montar(colega, 403, "PROVA", primeira.questao());
    }

    @Test
    void segmentoEmRascunhoSoApareceParaAAdministracaoEQuemJaComecou() throws Exception {
        var oficial = importar(admin);
        var iniciada = importar(admin);
        pedir(aluno, 200, HttpMethod.POST, "/prova/" + iniciada.prova() + "/iniciar", null);
        assertThat(pedir(aluno, 200, HttpMethod.GET, "/prova/publicas", null)).contains(oficial.prova(), iniciada.prova());
        int segmento = moverParaRascunho(oficial.prova());
        pedir(admin, 204, HttpMethod.PUT, "/prova/admin/" + iniciada.prova() + "/segmento", "{\"segmentoId\":" + segmento + "}");

        assertThat(busca(colega, "")).isEmpty();
        assertThat(busca(admin, "")).hasSize(2);
        montar(colega, 403, "PROVA", oficial.questao());
        montar(admin, 400, "PROVA", oficial.questao());
        responderQuiz(404, oficial.questao());
        assertThat(pedir(aluno, 200, HttpMethod.GET, "/prova/publicas", null)).contains(iniciada.prova()).doesNotContain(oficial.prova());
        pedir(aluno, 404, HttpMethod.GET, "/prova/" + oficial.prova() + "/questoes/aluno", null);
        pedir(aluno, 404, HttpMethod.POST, "/prova/" + oficial.prova() + "/iniciar", null);
        pedir(aluno, 200, HttpMethod.GET, "/prova/" + iniciada.prova() + "/questoes/aluno", null);
        pedir(aluno, 200, HttpMethod.POST, "/prova/" + iniciada.prova() + "/responder",
                "{\"respostas\":[{\"provaQuestaoId\":\"%s\",\"respostaEscolhida\":\"A\"}]}".formatted(iniciada.questao()));

        pedir(admin, 200, HttpMethod.PUT, "/segmentos/" + segmento,
                "{\"nome\":\"%s\",\"ordem\":9,\"situacao\":\"ATIVO\",\"revisao\":0}".formatted(marca));
        assertThat(busca(colega, "")).hasSize(2);
        pedir(aluno, 200, HttpMethod.GET, "/prova/" + oficial.prova() + "/questoes/aluno", null);
    }
}
