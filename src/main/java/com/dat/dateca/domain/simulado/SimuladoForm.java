package com.dat.dateca.domain.simulado;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Os filtros são os de {@link FiltroSimulado}.
 *
 * @param duracaoMinutos nulo = sem limite de tempo
 */
public record SimuladoForm(
        String disciplina,
        String especialidade,
        String assunto,
        String banca,
        Integer ano,
        FiltroSimulado.Situacao situacao,
        @NotNull @Min(1) @Max(Simulados.MAXIMO_QUESTOES) Integer quantidade,
        @Min(1) @Max(Simulados.DURACAO_MAXIMA_MINUTOS) Integer duracaoMinutos
) {
    FiltroSimulado filtro() {
        return new FiltroSimulado(disciplina, especialidade, assunto, banca, ano, situacao);
    }
}
