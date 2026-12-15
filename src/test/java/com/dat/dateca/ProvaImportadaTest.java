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
    @Autowired ImportJobRepository jobs;
    @Autowired ProvaService provas;
    @Autowired StudentRepository alunos;
    @Autowired UserRepository usuarios;
    @Autowired FileStoragePort storage;
    @Autowired EntityManager em;
    @Autowired StudentService cadastro;
    @Autowired PasswordEncoder encoder;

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
