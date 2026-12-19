package com.dat.dateca.shared;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Grupo local à prova. A publicação conserva uma cópia independente do rascunho. */
@Embeddable
public record SharedText(
        @NotNull @Column(name = "shared_text_id") UUID groupId,
        @NotBlank @Size(max = 12000) @Column(name = "shared_text", columnDefinition = "TEXT") String text
) {}
