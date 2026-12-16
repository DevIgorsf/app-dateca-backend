package com.dat.dateca.domain.gamificacao;

import java.time.LocalDate;

/**
 * @param definida falso quando o aluno ainda não escolheu e vale o padrão
 * @param feitas   questões respondidas nesta semana, de qualquer fonte
 */
public record MetaSemanalDTO(int questoes, boolean definida, long feitas, LocalDate semanaInicio,
                             LocalDate semanaFim) {
}
