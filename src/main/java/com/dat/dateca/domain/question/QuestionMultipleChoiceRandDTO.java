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
        // Só preenchidos quando a questão vem de uma prova publicada.
        String provaTitulo,
        Integer numeroQuestao
) {
    public QuestionMultipleChoiceRandDTO(QuestionMultipleChoice questionMultipleChoice) {
        this(
                questionMultipleChoice.getId(),
                questionMultipleChoice.getStatement(),
                questionMultipleChoice.getAlternativeA(),
                questionMultipleChoice.getAlternativeB(),
                questionMultipleChoice.getAlternativeC(),
                questionMultipleChoice.getAlternativeD(),
                questionMultipleChoice.getAlternativeE(),
                questionMultipleChoice.getImages().stream().map(ImageQuestionDTO::new).toList(),
                null,
                null
        );
    }

    public QuestionMultipleChoiceRandDTO(QuestaoDeProva q, List<ImageQuestionDTO> imagens) {
        this(q.id(), q.enunciado(), q.alternativa('A'), q.alternativa('B'), q.alternativa('C'), q.alternativa('D'),
                q.alternativa('E'), imagens, q.provaTitulo(), q.numero());
    }
}
