package com.dat.dateca.domain.caderno;

import java.time.LocalDate;

/**
 * @param proximaRevisao nulo quando a questão saiu do caderno ({@code concluida})
 */
public record RevisaoResultadoDTO(
        boolean correta,
        Character correctAnswer,
        String comment,
        int caixa,
        int acertosSeguidos,
        LocalDate proximaRevisao,
        boolean concluida,
        long restantesHoje
) {
}
