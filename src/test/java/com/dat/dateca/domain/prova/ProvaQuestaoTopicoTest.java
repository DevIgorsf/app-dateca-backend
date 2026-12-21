package com.dat.dateca.domain.prova;

import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProvaQuestaoTopicoTest {

    @Test
    void topicoVemDaQuestaoImportadaDepoisDaDisciplinaDepoisDoPadrao() {
        ProvaQuestao questao = questao("  Cálculo   I ");
        assertThat(questao.topico()).isEqualTo("Cálculo I");

        questao.vincularOrigem(origemComTopico("   "));
        assertThat(questao.topico()).isEqualTo("Cálculo I");

        questao.vincularOrigem(origemComTopico(" Derivadas "));
        assertThat(questao.topico()).isEqualTo("Derivadas");

        assertThat(questao(" ").topico()).isEqualTo(ProvaQuestao.SEM_TOPICO);
    }

    private static ProvaQuestao questao(String disciplina) {
        var form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q", "a", "b", "c", "d", "e", 'A', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        return new Prova(form, UUID.randomUUID(), true).getQuestoes().getFirst();
    }

    private static ExamQuestion origemComTopico(String topico) {
        ExamQuestion origem = new ExamQuestion(1, "Enunciado", 'A', 1, 0);
        origem.setTopic(topico);
        return origem;
    }
}
