package com.dat.dateca.domain.question;

import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.shared.storage.FileStoragePort;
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

    public QuestionMultipleChoiceRandDTO(ProvaQuestao q, FileStoragePort storage) {
        this(q.getId(), q.getStatement(), q.getAlternativeA(), q.getAlternativeB(), q.getAlternativeC(),
                q.getAlternativeD(), q.getAlternativeE(), q.getOrigem() == null ? q.getImagens().stream()
                        .map(bytes -> new ImageQuestionDTO(null, null, bytes, "image/jpeg", null)).toList() :
                q.getOrigem().getImages().stream()
                        .map(i -> new ImageQuestionDTO(null, null, storage.load(i.getStorageKey()), i.getContentType(), i.getAlternativeLabel()))
                        .toList(),
                q.getProva().getTitulo(),
                numeroNaProva(q));
    }

    // Questões importadas mantêm a numeração do caderno original, mesmo com anuladas omitidas.
    private static Integer numeroNaProva(ProvaQuestao q) {
        if (q.getOrigem() != null && q.getOrigem().getNumber() != null) {
            return q.getOrigem().getNumber();
        }
        return q.getOrdem() + 1;
    }
}
