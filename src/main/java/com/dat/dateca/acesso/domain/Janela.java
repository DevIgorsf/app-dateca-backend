package com.dat.dateca.acesso.domain;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/** Período em que o consumo é contado, no fuso dos alunos. TOTAL conta tudo o que existe. */
public enum Janela {
    DIA, MES, TOTAL;

    /** Início do período que contém {@code agora}, ou nulo em TOTAL. */
    public ZonedDateTime inicio(ZonedDateTime agora) {
        return switch (this) {
            case DIA -> agora.truncatedTo(ChronoUnit.DAYS);
            case MES -> agora.withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS);
            case TOTAL -> null;
        };
    }

    /** Fim exclusivo do período, quando o consumo volta a zero. Nulo em TOTAL. */
    public ZonedDateTime fim(ZonedDateTime agora) {
        return switch (this) {
            case DIA -> inicio(agora).plusDays(1);
            case MES -> inicio(agora).plusMonths(1);
            case TOTAL -> null;
        };
    }
}
