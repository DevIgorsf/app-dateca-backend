package com.dat.dateca.domain.simulado;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * @param disciplina     filtra pela disciplina da prova de origem; nulo = todas
 * @param topico         filtra pelo tópico da questão (o mesmo usado em Minha evolução); nulo = todos
 * @param duracaoMinutos nulo = sem limite de tempo
 */
public record SimuladoForm(
        String disciplina,
        String topico,
        @NotNull @Min(1) @Max(Simulados.MAXIMO_QUESTOES) Integer quantidade,
        @Min(1) @Max(Simulados.DURACAO_MAXIMA_MINUTOS) Integer duracaoMinutos
) {
}
