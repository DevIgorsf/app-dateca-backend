package com.dat.dateca.domain.caderno;

import java.time.LocalDate;

/**
 * Repetição espaçada pelo sistema de Leitner, com 4 caixas. Errar volta a questão para a caixa 1; acertar passa
 * para a caixa seguinte, com intervalo maior. Quatro acertos seguidos tiram a questão do caderno.
 *
 * <p>As datas são dias de Brasília: uma revisão "para daqui a 3 dias" vence à meia-noite de Brasília, não 72 h
 * depois.
 */
public final class Leitner {

    public static final int CAIXAS = 4;
    public static final int ACERTOS_PARA_SAIR = 4;

    /** Dias até a próxima revisão, por caixa (índice 0 = caixa 1). */
    private static final int[] INTERVALO_DIAS = {1, 3, 7, 15};

    private Leitner() {
    }

    /** @param proximaRevisao nulo quando a questão saiu do caderno */
    public record Agenda(int caixa, int acertosSeguidos, LocalDate proximaRevisao) {
        public boolean concluida() {
            return proximaRevisao == null;
        }
    }

    public static int intervaloDias(int caixa) {
        return INTERVALO_DIAS[caixa - 1];
    }

    /** Erro numa revisão ou em qualquer resposta (prova, quiz, simulado): volta para a caixa 1, revisão amanhã. */
    public static Agenda aoErrar(LocalDate dia) {
        return new Agenda(1, 0, dia.plusDays(intervaloDias(1)));
    }

    public static Agenda aoAcertar(int caixa, int acertosSeguidos, LocalDate dia) {
        int seguidos = acertosSeguidos + 1;
        if (seguidos >= ACERTOS_PARA_SAIR) {
            return new Agenda(caixa, seguidos, null);
        }
        int proximaCaixa = Math.min(CAIXAS, caixa + 1);
        return new Agenda(proximaCaixa, seguidos, dia.plusDays(intervaloDias(proximaCaixa)));
    }
}
