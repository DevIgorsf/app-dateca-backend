package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.question.PointsEnum;
import com.dat.dateca.domain.question.QuestionService;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Usa o MySQL do perfil dev, como os demais testes de integração; cada teste é desfeito no fim. */
@SpringBootTest
@Transactional
class DesempenhoRegistroIntegracaoTest {

    @Autowired ProvaService provaService;
    @Autowired ProvaRepository provas;
    @Autowired ProvaSubmissaoRepository submissoes;
    @Autowired StudentRepository alunos;
    @Autowired DesempenhoService desempenhoService;
    @Autowired DesempenhoQuestaoRepository desempenho;
    @Autowired EntityManager em;
    @Autowired QuestionService quiz;

    @Test
    void responderProvaGravaODesempenhoNaMesmaTransacaoEUmaVezSo() {
        Student aluno = alunos.save(new Student(new StudentCadastro(990000501L, "Desempenho", "1", "d@example.org")));
        var questoes = List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", "e", 'B', null));
        var form = new ProvaForm("Prova", null, "Álgebra", PointsEnum.EASY, null, questoes,
                null, null, null, null, VisibilidadeProva.TODOS, null);
        Prova prova = provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
        UUID q1 = prova.getQuestoes().get(0).getId();

        provaService.responder(prova.getId(),
                new ProvaResponderForm(List.of(new ProvaRespostaForm(q1, 'A'))), aluno);
        em.flush();
        em.clear();

        var submissao = submissoes.findAll().stream()
                .filter(s -> s.getStudentId().equals(aluno.getId())).findFirst().orElseThrow();
        var linhas = desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao.getId());
        assertThat(linhas).hasSize(2);
        assertThat(linhas).filteredOn(DesempenhoQuestao::isAcertou).singleElement()
                .extracting(DesempenhoQuestao::getProvaQuestaoId).isEqualTo(q1);
        assertThat(linhas).allMatch(l -> l.getTopico().equals("Álgebra"));

        assertThat(desempenhoService.registrarSubmissao(submissao)).isZero();
        em.flush();
        assertThat(desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao.getId())).hasSize(2);
    }

    @Test
    void quizComQuestaoDeProvaGravaUmaLinhaPorRespostaSoParaAlunos() {
        Student aluno = alunos.save(new Student(new StudentCadastro(990000502L, "Quiz", "1", "q@example.org")));
        var conta = new com.dat.dateca.domain.user.User(null, aluno.getRegistrationNumber().toString(), "teste",
                com.dat.dateca.domain.user.RoleEnum.STUDENT);
        em.persist(conta);
        aluno.vincular(conta);
        var form = new ProvaForm("Prova", null, "Geometria", PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'C', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        UUID questao = provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true)).getQuestoes().getFirst().getId();

        quiz.answerQuestion(questao.toString(), "c", "990000502");
        quiz.answerQuestion(questao.toString(), "A", "990000502");
        quiz.answerQuestion(questao.toString(), "C", "admin@dateca.com");
        em.flush();

        var linhas = desempenho.findAll().stream()
                .filter(l -> l.getProvaQuestaoId().equals(questao)).toList();
        assertThat(linhas).hasSize(2).allSatisfy(l -> {
            assertThat(l.getFonte()).isEqualTo(FonteDesempenho.QUIZ);
            assertThat(l.getStudentId()).isEqualTo(aluno.getId());
            assertThat(l.getTopico()).isEqualTo("Geometria");
        });
        assertThat(linhas).extracting(DesempenhoQuestao::isAcertou).containsExactlyInAnyOrder(true, false);
    }
}
