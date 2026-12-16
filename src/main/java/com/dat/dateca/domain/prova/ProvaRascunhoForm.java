package com.dat.dateca.domain.prova;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Respostas marcadas até agora. Substitui o rascunho anterior inteiro; lista vazia limpa o rascunho. */
public record ProvaRascunhoForm(
        @NotNull @Valid List<ProvaRespostaForm> respostas
) {
}
