package com.dat.dateca;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.student.StudentRegistration;
import com.dat.dateca.domain.student.StudentService;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.importacao.application.dto.UpdateAlternativeDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateQuestionDraftCommand;
import com.dat.dateca.importacao.domain.*;
import com.dat.dateca.importacao.domain.exceptions.PublishValidationException;
import com.dat.dateca.importacao.infrastructure.persistence.ImportJobRepository;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
class ProvaImportadaTest {
    @Autowired ImportJobApplicationService importacao;
    @Autowired com.dat.dateca.importacao.application.EdicaoProvaService edicao;
    @Autowired ImportJobRepository jobs;
    @Autowired ProvaService provas;
    @Autowired StudentRepository alunos;
    @Autowired UserRepository usuarios;
    @Autowired FileStoragePort storage;
    @Autowired EntityManager em;
    @Autowired StudentService cadastro;
    @Autowired PasswordEncoder encoder;

    @Test
    void cadastroManualPermiteRetomarIncompletaSemPublicar() {
        var draft = importacao.createDraft("Manual", null, 42L);
        var id = draft.importJobId();
        var q = new UpdateQuestionDraftCommand(null, 1, "", false, null, null,
                List.of(new UpdateAlternativeDraftCommand('A', "")), true, null, "Saúde");
        var saved = importacao.updateDraft(id, new UpdateExamDraftCommand("Manual", null, null, null, null, List.of(q)));
        assertThat(saved.questions().getFirst().id()).isNotNull();
        em.clear();
        assertThat(importacao.getDraft(id).questions().getFirst().topic()).isEqualTo("Saúde");
        assertThat(importacao.getDraft(id).questions().getFirst().needsReview()).isTrue();
        assertThat(importacao.drafts(42L)).anyMatch(s -> s.id().equals(id) && !s.pdf());
        assertThat(importacao.drafts(43L)).noneMatch(s -> s.id().equals(id));
        assertThatThrownBy(() -> importacao.publish(id, 42L)).isInstanceOf(PublishValidationException.class);
    }

    @Test
    void pdfAssistidoAbreDiretoNoRascunho() throws Exception {
        try (var stream = getClass().getResourceAsStream("/importacao/2025_caderno_1_preliminar.pdf")) {
            var pdf = new org.springframework.mock.web.MockMultipartFile("file", "original.pdf", "application/pdf", stream);
            var draft = importacao.createDraft("Com PDF", pdf, 42L);
            var id = draft.importJobId();
            try {
                assertThat(importacao.original(id)).isEqualTo(pdf.getBytes());
                assertThat(importacao.drafts(42L)).anyMatch(s -> s.id().equals(id) && s.pdf());
                assertThat(draft.questions()).isEmpty();
            } finally {
                storage.delete(jobs.findById(id).orElseThrow().getStorageKey());
            }
        }
    }

    @Test
    void alunoEscolheSenhaSemDependerDeEmail() {
        String senha = UUID.randomUUID().toString();
        cadastro.cadastroAluno(new StudentRegistration(987654322L, "Novo aluno", "123", "aluno@example.org", senha));
        em.flush();
        em.clear();
        var usuario = usuarios.findByLogin("987654322");
        assertThat(encoder.matches(senha, usuario.getPassword())).isTrue();
        assertThat(alunos.findByRegistrationNumber("987654322").getName()).isEqualTo("Novo aluno");
    }

    private ImportJob preparar(Long autor, String imagem, Character correta) {
        var job = new ImportJob("teste.pdf", 100L, "teste", autor);
        var draft = new ExamDraft("Simulado", null, 2026, null, "Física", null);
        var questao = new QuestionDraft(1, "Enunciado", false, correta, 1, false, 0);
        questao.addAlternative(new AlternativeDraft('A', "Uma", 0));
        questao.addAlternative(new AlternativeDraft('B', "Duas", 1));
        if (imagem != null) questao.addImage(new QuestionImageDraft(imagem, "image/png", 0));
        draft.addQuestion(questao);
        job.attachDraft(draft);
        return jobs.saveAndFlush(job);
    }

    @Test
    void edicaoMantemLinkEOriginalAteAplicar() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        var aluno = alunos.save(new Student(new StudentCadastro(987654319L, "Teste", "123", "editar@example.org")));
        String imagem = storage.store(new byte[]{1, 2, 3}, "edicao.png");
        try {
            var job = preparar(autor.getId(), imagem, 'A');
            var publicado = importacao.publish(job.getId(), autor.getId(), true);
            var id = publicado.provaId();
            em.flush();
            em.clear();
            var original = edicao.abrir(id).draft().questions().getFirst();
            var alternativas = List.of(new UpdateAlternativeDraftCommand('A', "Sim"),
                    new UpdateAlternativeDraftCommand('B', "Não"));
            var atualizada = new UpdateQuestionDraftCommand(original.id(), 1, "Corrigida", false, 'B', 1, alternativas);
            var nova = new UpdateQuestionDraftCommand(null, 2, "Adicionada", false, 'A', 2, alternativas);
            var comando = new UpdateExamDraftCommand("Título editado", null, 2026, null, "Física", List.of(atualizada, nova));
            edicao.salvar(id, comando, false);
            em.flush();
            em.clear();
            assertThat(edicao.abrir(id).draft().questions()).hasSize(2);
            assertThat(provas.buscarDetalheAdmin(id).questoes()).hasSize(1);
            edicao.salvar(id, comando, true);
            em.flush();
            em.clear();
            var prova = provas.buscarParaAluno(id, aluno);
            assertThat(prova.titulo()).isEqualTo("Título editado");
            assertThat(prova.questoes()).extracting(ProvaQuestaoAlunoDTO::statement).containsExactly("Corrigida", "Adicionada");
            assertThat(prova.questoes().getFirst().imagens()).containsExactly("data:image/png;base64,AQID");
            assertThat(provas.buscarDetalheAdmin(id).emAndamento()).isOne();
            assertThatThrownBy(() -> edicao.salvar(id, comando, true)).isInstanceOf(ProvaConflitoException.class);
            provas.responder(id, new ProvaResponderForm(List.of(new ProvaRespostaForm(prova.questoes().getFirst().id(), 'B'))), aluno);
            em.flush();
            em.clear();
            assertThatThrownBy(() -> edicao.salvar(id, comando, true)).isInstanceOf(ProvaConflitoException.class);
        } finally {
            storage.delete(imagem);
        }
    }

    @Test
    void revisaoPublicacaoResolucaoERanking() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.PROFESSOR));
        var aluno = alunos.save(new Student(new StudentCadastro(987654321L, "Teste", "123", "teste@example.org")));
        String imagem = storage.store(new byte[]{1, 2, 3}, "teste.png");
        try {
            var job = preparar(autor.getId(), imagem, 'A');
            var id = job.getExamDraft().getQuestions().getFirst().getId();
            var questao = new UpdateQuestionDraftCommand(id, 1, "Revisada", false, 'B', 1,
                    List.of(new UpdateAlternativeDraftCommand('A', "Uma"), new UpdateAlternativeDraftCommand('B', "Duas")));
            importacao.updateDraft(job.getId(), new UpdateExamDraftCommand("Simulado", null, 2026, null, "Física", List.of(questao)));
            var resultado = importacao.publish(job.getId(), autor.getId(), true);
            em.flush();
            em.clear();
            var prova = resultado.provaId();
            assertThat(provas.listarPublicas(aluno)).extracting(ProvaResumoDTO::id).contains(prova);
            var item = provas.buscarParaAluno(prova, aluno).questoes().getFirst();
            assertThat(item.statement()).isEqualTo("Revisada");
            assertThat(item.imagens()).containsExactly("data:image/png;base64,AQID");
            var respostas = new ProvaResponderForm(List.of(new ProvaRespostaForm(item.id(), 'B')));
            assertThat(provas.responder(prova, respostas, aluno).acertos()).isOne();
            assertThat(provas.ranking(prova, aluno)).extracting(ProvaRankingDTO::studentId).containsExactly(aluno.getId());
            assertThatThrownBy(() -> provas.responder(prova, respostas, aluno)).isInstanceOf(ProvaConflitoException.class);
        } finally {
            storage.delete(imagem);
        }
    }

    @Test
    void disponibilizaExameDoAcervoUmaUnicaVez() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        var job = preparar(autor.getId(), null, 'A');
        var exame = importacao.publish(job.getId(), autor.getId()).examId();
        var prova = edicao.disponibilizar(exame);
        em.flush();
        em.clear();
        assertThat(edicao.disponibilizar(exame)).isEqualTo(prova);
        assertThat(provas.buscarDetalheAdmin(prova).questoes()).hasSize(1);
    }

    @Test
    void semOpcaoDeAtividadeMantemApenasExame() {
        var job = preparar(1L, null, null);
        assertThat(importacao.publish(job.getId(), 1L).provaId()).isNull();
    }

    @Test
    void semGabaritoNaoCriaAtividade() {
        var job = preparar(1L, null, null);
        assertThatThrownBy(() -> importacao.publish(job.getId(), 1L, true))
                .isInstanceOf(PublishValidationException.class);
    }
}
