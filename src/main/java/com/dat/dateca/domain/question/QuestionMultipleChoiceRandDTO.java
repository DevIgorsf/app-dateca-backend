package com.dat.dateca.domain.question;

import com.dat.dateca.questoes.contracts.QuestaoDeProva;
import java.io.Serializable;

import java.util.List;

public record QuestionMultipleChoiceRandDTO(
        Serializable id,
        String statement,
        String alternativeA,
        String alternativeB,
        String alternativeC,
        String alternativeD,
        String alternativeE,
        List<ImageQuestionDTO> images,
        String provaTitulo,
        Integer numeroQuestao
) {
    public QuestionMultipleChoiceRandDTO(QuestaoDeProva q, List<ImageQuestionDTO> imagens) {
        this(q.id(), q.enunciado(), q.alternativa('A'), q.alternativa('B'), q.alternativa('C'), q.alternativa('D'),
                q.alternativa('E'), imagens, q.provaTitulo(), q.numero());
    }
}
