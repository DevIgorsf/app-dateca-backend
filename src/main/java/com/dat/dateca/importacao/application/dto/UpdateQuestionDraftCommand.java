package com.dat.dateca.importacao.application.dto;

import com.dat.dateca.shared.SharedText;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record UpdateQuestionDraftCommand(UUID id, @NotNull Integer number, @NotNull String statement, boolean annulled,
                                          Character correctAlternativeLabel, Integer sourcePageNumber,
                                          @NotNull @Valid List<UpdateAlternativeDraftCommand> alternatives,
                                          boolean needsReview, List<UUID> imageIds,
                                          @jakarta.validation.constraints.Size(max = 255) String topic, @Valid SharedText sharedText) {
    public UpdateQuestionDraftCommand(UUID id, Integer number, String statement, boolean annulled,
                                      Character correct, Integer page, List<UpdateAlternativeDraftCommand> alternatives) {
        this(id, number, statement, annulled, correct, page, alternatives, false, null, null, null);
    }
}
