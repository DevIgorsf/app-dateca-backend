package com.dat.dateca.importacao;

import com.dat.dateca.Contas;
import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseForm;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.question.BancoEditorialService;
import com.dat.dateca.domain.question.ImageQuestion;
import com.dat.dateca.domain.question.QuestionMultipleChoice;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.importacao.application.EdicaoProvaService;
import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.importacao.application.dto.UpdateAlternativeDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateQuestionDraftCommand;
import com.dat.dateca.importacao.domain.AlternativeDraft;
import com.dat.dateca.importacao.domain.ExamDraft;
import com.dat.dateca.importacao.domain.ImportJob;
import com.dat.dateca.importacao.domain.QuestionDraft;
import com.dat.dateca.importacao.domain.QuestionImageDraft;
import com.dat.dateca.infra.security.TokenService;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.shared.SharedText;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** AR5. Cópia do banco para um rascunho, autoria entre versões e tradução dos erros pela API. */
@SpringBootTest
@Transactional
class ReusoDeQuestoesIntegracaoTest {
    private static final com.dat.dateca.identidade.contracts.ContaAutenticada ADMIN =
            new com.dat.dateca.identidade.contracts.ContaAutenticada(0, com.dat.dateca.identidade.contracts.Papel.ADMIN);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2};

    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired ImportJobApplicationService importacao;
    @Autowired EdicaoProvaService edicao;
    @Autowired BancoEditorialService editorial;
    @Autowired FileStoragePort arquivos;
    @Autowired EntityManager em;
    @Autowired JsonMapper json;

    private MockMvc mvc;
    private final List<String> chaves = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @AfterEach
    void apagarArquivos() {
        chaves.forEach(arquivos::delete);
    }

    @Test
    void copiaQuestaoDeProvaComTextoBaseImagemEClassificacaoSemAlterarAOriginal() throws Exception {
        var admin = conta(RoleEnum.ADMIN);
        var base = new SharedText(UUID.randomUUID(), "Caso clínico");
        String chave = guardar(new byte[]{1, 2, 3});
        UUID prova = publicar(admin, base, chave);
        var original = em.find(Prova.class, prova).getQuestoes().getFirst();
        UUID destino = rascunho(admin);

        var resposta = reutilizar(admin, original.getId().toString(), destino, null);

        assertThat(resposta.getStatus()).isEqualTo(200);
        em.flush();
        em.clear();
        var copia = em.find(ImportJob.class, destino).getExamDraft().getQuestions().getFirst();
        assertThat(copia.getStatement()).isEqualTo("Enunciado");
        assertThat(copia.getSharedText().text()).isEqualTo("Caso clínico");
        assertThat(copia.getSharedText().groupId()).isNotEqualTo(base.groupId());
        assertThat(copia.getCorrectAlternativeLabel()).isEqualTo('B');
        assertThat(copia.isNeedsReview()).isTrue();
        assertThat(copia.getTopic()).isEqualTo("Cardiologia");
        assertThat(copia.getAlternatives()).extracting(AlternativeDraft::getLabel).containsExactly('A', 'B');
        assertThat(copia.getImages()).singleElement().satisfies(i -> {
            assertThat(i.getStorageKey()).isEqualTo(chave);
            assertThat(i.getAlternativeLabel()).isEqualTo('B');
        });
        assertThat(em.find(Prova.class, prova).getQuestoes().getFirst().getStatement())
                .isEqualTo("Caso clínico\n\nEnunciado");

        editorial.salvar(Contas.de(admin), List.of(original.getId().toString()),
                new BancoEditorialService.Ficha("Medicina", "", "Arritmias", null, null), false);
        reutilizar(admin, original.getId().toString(), destino, null);
        em.flush();
        em.clear();
        var questoes = em.find(ImportJob.class, destino).getExamDraft().getQuestions();
        assertThat(questoes).extracting(QuestionDraft::getNumber).containsExactly(1, 2);
        assertThat(questoes.getLast().getTopic()).isEqualTo("Arritmias");
    }

    @Test
    void copiaQuestaoAvulsaGuardandoAImagemEmbutida() throws Exception {
        var admin = conta(RoleEnum.ADMIN);
        var curso = new Course(new CourseForm(null, "AR5" + UUID.randomUUID().toString().substring(0, 8), "Redes", 1, List.of()));
        em.persist(curso);
        var avulsa = new QuestionMultipleChoice("Avulsa", PointsEnum.HARD, curso, null, 'C', "a", "", "c", null, null);
        em.persist(avulsa);
        var imagem = new ImageQuestion();
        imagem.setImagem(PNG);
        imagem.setQuestion(avulsa);
        em.persist(imagem);
        em.flush();
        em.clear();
        UUID destino = rascunho(admin);

        assertThat(reutilizar(admin, avulsa.getId().toString(), destino, null).getStatus()).isEqualTo(200);

        em.flush();
        em.clear();
        var copia = em.find(ImportJob.class, destino).getExamDraft().getQuestions().getFirst();
        assertThat(copia.getStatement()).isEqualTo("Avulsa");
        assertThat(copia.getAlternatives()).extracting(AlternativeDraft::getLabel).containsExactly('A', 'C');
        var figura = copia.getImages().getFirst();
        chaves.add(figura.getStorageKey());
        assertThat(figura.getContentType()).isEqualTo("image/png");
        assertThat(arquivos.load(figura.getStorageKey())).isEqualTo(PNG);
    }

    @Test
    void recusaBancoAlheioRascunhoAlheioEVersaoSubstituida() throws Exception {
        var autor = conta(RoleEnum.PROFESSOR);
        var admin = conta(RoleEnum.ADMIN);
        UUID prova = publicar(autor, null, null);
        String questao = em.find(Prova.class, prova).getQuestoes().getFirst().getId().toString();
        UUID original = em.find(Prova.class, prova).getQuestoes().getFirst().getOrigem().getExam().getSourceImportJobId();

        // P1: o editor de versões abre para o professor autor e recusa outro professor, inclusive pela URL direta.
        assertThat(chamar(get("/prova/admin/" + prova + "/edicao"), autor).getStatus()).isEqualTo(200);
        assertThat(chamar(get("/prova/admin/" + prova + "/edicao"), conta(RoleEnum.PROFESSOR)).getStatus()).isEqualTo(403);
        assertThat(chamar(get("/prova/admin/" + prova + "/edicao/original"), conta(RoleEnum.PROFESSOR)).getStatus())
                .isEqualTo(403);

        assertThat(reutilizar(autor, questao, rascunho(autor), null).getStatus()).isEqualTo(403);
        assertThat(reutilizar(admin, questao, rascunho(autor), null).getStatus()).isEqualTo(403);
        // O professor edita a própria prova, mas copiar questões do banco para o editor continua com a administração.
        assertThat(reutilizar(autor, questao, original, prova).getStatus()).isEqualTo(403);
        assertThat(reutilizar(admin, questao, original, prova).getStatus()).isEqualTo(200);

        UUID nova = edicao.salvar(ADMIN, prova, comando("Corrigida"), true).provaId();
        em.flush();
        em.clear();
        var substituida = reutilizar(admin, questao, original, prova);
        assertThat(substituida.getStatus()).isEqualTo(409);
        assertThat(substituida.getContentAsString(StandardCharsets.UTF_8)).contains("Abra a versão atual da prova.");
        assertThat(em.find(Prova.class, nova).getVersao()).isEqualTo(2);
        assertThat(em.find(Prova.class, nova).getUsuarioImportadorId()).isEqualTo(autor.getId());
        assertThat(em.find(Prova.class, nova).getCriadorId()).isEqualTo(em.find(Prova.class, prova).getCriadorId());
    }

    @Test
    void pdfOriginalAcompanhaAPublicacaoEANovaVersao() throws Exception {
        var admin = conta(RoleEnum.ADMIN);
        byte[] pdf;
        try (var stream = getClass().getResourceAsStream("/importacao/2025_caderno_1_preliminar.pdf")) {
            pdf = stream.readAllBytes();
        }
        var arquivo = new org.springframework.mock.web.MockMultipartFile("file", "original.pdf", "application/pdf", pdf);
        UUID job = importacao.createDraft("Com PDF", arquivo, admin.getId()).importJobId();
        chaves.add(em.find(ImportJob.class, job).getStorageKey());
        importacao.updateDraft(job, comando("Primeira"));
        UUID prova = importacao.publish(job, admin.getId(), true).provaId();
        assertThat(edicao.pdf(ADMIN, prova)).isEqualTo(pdf);

        UUID nova = edicao.salvar(ADMIN, prova, comando("Segunda"), true).provaId();
        em.flush();
        em.clear();
        assertThat(edicao.pdf(ADMIN, nova)).isEqualTo(pdf);
        assertThat(edicao.abrir(ADMIN, nova).pdf()).isTrue();
        assertThat(em.find(Prova.class, prova).getQuestoes().getFirst().getStatement()).isEqualTo("Primeira");
        assertThat(em.find(Prova.class, nova).getQuestoes().getFirst().getStatement()).isEqualTo("Segunda");
    }

    @Test
    void traduzOsErrosDeCadaModuloEMantemORecebimentoDaDificuldade() throws Exception {
        var admin = conta(RoleEnum.ADMIN);
        var ausente = chamar(get("/importacao/provas/" + UUID.randomUUID() + "/rascunho"), admin);
        assertThat(ausente.getStatus()).isEqualTo(404);
        var exame = chamar(post("/exames/" + UUID.randomUUID() + "/atividade"), admin);
        assertThat(exame.getStatus()).isEqualTo(404);
        assertThat(exame.getContentAsString(StandardCharsets.UTF_8)).contains("Exame não encontrado.");

        UUID vazio = rascunho(admin);
        var publicacao = chamar(post("/importacao/provas/" + vazio + "/publicar"), admin);
        assertThat(publicacao.getStatus()).isEqualTo(400);
        assertThat(publicacao.getContentAsString(StandardCharsets.UTF_8)).contains("ao menos uma questão");

        var quiz = chamar(post("/questao/answerQuestion/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correctAnswer\":\"Z\"}"), admin);
        assertThat(quiz.getStatus()).isEqualTo(400);
        assertThat(quiz.getContentAsString(StandardCharsets.UTF_8)).contains("Selecione uma alternativa válida");

        assertThat(json.readValue("\"Médio\"", PointsEnum.class)).isEqualTo(PointsEnum.REGULAR);
        assertThat(json.writeValueAsString(PointsEnum.HARD)).isEqualTo("\"HARD\"");
    }

    private MockHttpServletResponse reutilizar(User conta, String questao, UUID job, UUID prova) throws Exception {
        var pedido = post("/questao/editorial/" + questao + "/reutilizar/" + job);
        return chamar(prova == null ? pedido : pedido.param("provaId", prova.toString()), conta);
    }

    private MockHttpServletResponse chamar(MockHttpServletRequestBuilder pedido, User conta) throws Exception {
        return mvc.perform(pedido.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.gerarToken(conta)))
                .andReturn().getResponse();
    }

    private User conta(RoleEnum papel) {
        var conta = new User(null, UUID.randomUUID().toString(), "senha-nao-usada", papel);
        em.persist(conta);
        em.flush();
        return conta;
    }

    private String guardar(byte[] conteudo) {
        String chave = arquivos.store(conteudo, "ar5.png");
        chaves.add(chave);
        return chave;
    }

    private UUID rascunho(User autor) {
        return importacao.createDraft("Destino", null, autor.getId()).importJobId();
    }

    private UUID publicar(User autor, SharedText base, String chave) {
        var job = new ImportJob("teste.pdf", 100L, "teste", autor.getId());
        var draft = new ExamDraft("AR5", null, 2026, null, "Medicina", null);
        var questao = new QuestionDraft(1, "Enunciado", false, 'B', 1, false, 0);
        questao.setSharedText(base);
        questao.setTopic("Cardiologia");
        questao.addAlternative(new AlternativeDraft('A', "Uma", 0));
        questao.addAlternative(new AlternativeDraft('B', "Duas", 1));
        if (chave != null) {
            var imagem = new QuestionImageDraft(chave, "image/png", 0);
            imagem.setAlternativeLabel('B');
            questao.addImage(imagem);
        }
        draft.addQuestion(questao);
        job.attachDraft(draft);
        em.persist(job);
        UUID prova = importacao.publish(job.getId(), autor.getId(), true).provaId();
        em.flush();
        em.clear();
        return prova;
    }

    private static UpdateExamDraftCommand comando(String enunciado) {
        var alternativas = List.of(new UpdateAlternativeDraftCommand('A', "Uma"), new UpdateAlternativeDraftCommand('B', "Duas"));
        return new UpdateExamDraftCommand("AR5", null, 2026, null, "Medicina",
                List.of(new UpdateQuestionDraftCommand(null, 1, enunciado, false, 'A', 1, alternativas)));
    }
}
