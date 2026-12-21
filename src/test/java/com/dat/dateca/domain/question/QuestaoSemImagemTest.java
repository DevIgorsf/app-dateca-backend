package com.dat.dateca.domain.question;

import com.dat.dateca.domain.course.Course;
import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuestaoSemImagemTest {
    /** A API gravava a questão e respondia 500 ao montar a resposta. */
    @Test
    void questaoNovaSemImagemPodeSerDevolvida() {
        var form = new QuestionForm("Quanto é 2 + 2?", PointsEnum.EASY, 1L, 'A', "4", "5", "6", "7", "8");

        var disciplina = new Course();
        org.springframework.test.util.ReflectionTestUtils.setField(disciplina, "professorList", java.util.List.of());

        var resposta = new QuestionMultipleDTO(new QuestionMultipleChoice(form, null, disciplina));

        assertThat(resposta.images()).isEmpty();
        assertThat(resposta.correctAnswer()).isEqualTo('A');
    }
}
