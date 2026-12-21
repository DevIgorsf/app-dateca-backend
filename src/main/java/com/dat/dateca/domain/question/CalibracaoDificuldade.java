package com.dat.dateca.domain.question;

import com.dat.dateca.questoes.contracts.PointsEnum;

/**
 * Dificuldade medida pelo histórico real de acertos de uma questão.
 *
 * Usa as faixas usuais da Teoria Clássica dos Testes: 70% ou mais de acerto é fácil, menos de 30% é difícil.
 * Com poucas respostas a taxa oscila demais, então abaixo de {@link #MINIMO_RESPOSTAS} a calibração fica nula
 * e vale a dificuldade declarada por quem criou a questão.
 */
public record CalibracaoDificuldade(long respostas, long acertos, Double taxaAcerto, PointsEnum calibrada) {

    public static final int MINIMO_RESPOSTAS = 10;
    static final double LIMITE_FACIL = 0.7;
    static final double LIMITE_DIFICIL = 0.3;

    public static CalibracaoDificuldade de(long respostas, long acertos) {
        if (respostas <= 0) {
            return new CalibracaoDificuldade(0, 0, null, null);
        }
        double taxa = Math.round((double) acertos / respostas * 1000) / 1000.0;
        PointsEnum calibrada = null;
        if (respostas >= MINIMO_RESPOSTAS) {
            calibrada = taxa >= LIMITE_FACIL ? PointsEnum.EASY
                    : taxa >= LIMITE_DIFICIL ? PointsEnum.REGULAR
                    : PointsEnum.HARD;
        }
        return new CalibracaoDificuldade(respostas, acertos, taxa, calibrada);
    }

    /** A calibrada quando há respostas suficientes; senão a declarada. */
    public PointsEnum efetiva(PointsEnum declarada) {
        return calibrada != null ? calibrada : declarada;
    }
}
