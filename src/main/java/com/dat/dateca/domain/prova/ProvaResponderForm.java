package com.dat.dateca.domain.prova;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Questões sem resposta podem ficar de fora: contam como erro. */
public record ProvaResponderForm(
        @NotNull @Valid List<ProvaRespostaForm> respostas
) {
}
