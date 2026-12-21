package com.dat.dateca;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.course.*;
import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.question.*;
import com.dat.dateca.domain.student.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
class QuizTest {
    private static final ContaAutenticada ADMIN = new ContaAutenticada(1L, Papel.ADMIN);

    @Autowired QuestionService quiz;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired EntityManager em;

    @Test
    void sorteiaQuestaoPublicaComDuasAlternativasECorrigeSemSubmeterProva() {
        var id = criarProva(true, VisibilidadeProva.TODOS, null);
        var aluno = alunos.save(new Student(null, 12345L, "Aluno", null, null, 1, 0));
        var conta = new com.dat.dateca.domain.user.User(null, aluno.getRegistrationNumber().toString(), "teste",
                com.dat.dateca.domain.user.RoleEnum.STUDENT);
        em.persist(conta);
        aluno.vincular(conta.getId());
        var q = quiz.getQuestionAleatoria(Contas.de(conta));
        assertThat(q.id()).isEqualTo(id);
        assertThat(q.statement()).isEqualTo("Pergunta");
        assertThat(q.alternativeC()).isNull();
        assertThatThrownBy(() -> quiz.answerQuestion(id.toString(), "D", Contas.de(conta)))
                .isInstanceOf(QuestaoInvalidaException.class);
        assertThat(quiz.answerQuestion(id.toString(), "B", Contas.de(conta)).result()).isFalse();
        assertThat(quiz.answerQuestion(id.toString(), "A", Contas.de(conta)).result()).isTrue();
        em.flush();
        em.clear();
        assertThat(alunos.findById(aluno.getId()).orElseThrow().getPoints()).isEqualTo(5);
        assertThat(quiz.getQuestionResult()).isEqualTo(new QuestionResultDTO(2, 1));
    }

    @Test
    void corrigeRespostaDeAdministradorSemPontuarNemRegistrar() {
        var id = criarProva(true, VisibilidadeProva.TODOS, null);
        var q = quiz.getQuestionAleatoria(ADMIN);
        assertThat(q.provaTitulo()).isEqualTo("Quiz");
        assertThat(q.numeroQuestao()).isEqualTo(1);
        assertThat(quiz.answerQuestion(id.toString(), "A", new ContaAutenticada(1L, Papel.ADMIN)).result()).isTrue();
        assertThat(quiz.getQuestionResult()).isEqualTo(new QuestionResultDTO(0, 0));
    }

    @Test
    void naoSorteiaNemCorrigeQuestoesIndisponiveis() {
        criarProva(false, VisibilidadeProva.TODOS, null);
        criarProva(true, VisibilidadeProva.TODOS, LocalDate.now().plusDays(1));
        var id = criarProva(true, VisibilidadeProva.AMIGOS, null);
        assertThatThrownBy(() -> quiz.getQuestionAleatoria(ADMIN)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> quiz.answerQuestion(id.toString(), "A", new ContaAutenticada(0L, Papel.STUDENT)))
                .isInstanceOf(EntityNotFoundException.class).hasMessageContaining("indisponível");
    }

    @Test
    void naoUsaQuestoesAvulsas() {
        var curso = new Course(new CourseForm(null, "QUIZ", "Quiz", 1, List.of()));
        em.persist(curso);
        var q = new QuestionMultipleChoice("Avulsa", PointsEnum.HARD, curso, null, 'B', "A", "B", "C", "D", "E");
        em.persist(q);
        em.flush();
        assertThatThrownBy(() -> quiz.getQuestionAleatoria(ADMIN)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> quiz.answerQuestion(q.getId().toString(), "B", new ContaAutenticada(0L, Papel.STUDENT)))
                .isInstanceOf(EntityNotFoundException.class).hasMessageContaining("indisponível");
    }

    private UUID criarProva(boolean publicada, VisibilidadeProva acesso, LocalDate abertura) {
        var q = new ProvaQuestaoForm("Pergunta", "Sim", "Não", null, null, null, 'A', null);
        var form = new ProvaForm("Quiz", null, "Teste", PointsEnum.EASY, null, List.of(q),
                abertura, null, null, null, acesso, null);
        var prova = new Prova(form, UUID.randomUUID(), publicada);
        prova.tornarOficial();
        return provas.saveAndFlush(prova).getQuestoes().getFirst().getId();
    }
}
