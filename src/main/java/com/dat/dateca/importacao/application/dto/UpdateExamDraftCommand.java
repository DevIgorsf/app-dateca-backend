package com.dat.dateca.importacao.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** @param segmentoId nulo mantém o segmento atual */
public record UpdateExamDraftCommand(@NotBlank String title, String institution, Integer year, String edition,
                                      String subjectArea, @NotNull @Valid List<UpdateQuestionDraftCommand> questions,
                                      Long segmentoId) {

    public UpdateExamDraftCommand(String title, String institution, Integer year, String edition, String subjectArea,
                                  List<UpdateQuestionDraftCommand> questions) {
        this(title, institution, year, edition, subjectArea, questions, null);
    }

    public UpdateExamDraftCommand semSegmento() {
        return new UpdateExamDraftCommand(title, institution, year, edition, subjectArea, questions);
    }
}
