package com.dat.dateca.domain.gamificacao;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MetaSemanalForm(@NotNull @Min(MetaSemanal.MINIMO) @Max(MetaSemanal.MAXIMO) Integer questoes) {
}
