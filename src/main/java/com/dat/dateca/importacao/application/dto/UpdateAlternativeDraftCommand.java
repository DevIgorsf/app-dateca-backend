package com.dat.dateca.importacao.application.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record UpdateAlternativeDraftCommand(@NotNull Character label, @NotNull String text, List<@NotNull UUID> imageIds) {
    public UpdateAlternativeDraftCommand(Character label, String text) {
        this(label, text, null);
    }
}
