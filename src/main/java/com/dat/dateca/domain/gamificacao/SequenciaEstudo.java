package com.dat.dateca.domain.gamificacao;

import java.time.LocalDate;
import java.util.Collection;
import java.util.TreeSet;

/**
 * Dias seguidos de estudo, com folga. A cada {@link #DIAS_POR_FOLGA} dias estudados na sequência o aluno ganha uma
 * folga, até {@link #MAXIMO_FOLGAS}. Um dia sem estudo gasta uma folga sozinho e a sequência continua; sem folga, ela
 * quebra e as folgas zeram. O dia de hoje ainda não conta como falta. {@code atual} conta só os dias estudados.
 */
public record SequenciaEstudo(int atual, int melhor, boolean estudouHoje, LocalDate ultimoDia, int folgas,
                              LocalDate folgaUsadaEm) {

    public static final int DIAS_POR_FOLGA = 7;
    public static final int MAXIMO_FOLGAS = 2;

    public SequenciaEstudo(int atual, int melhor, boolean estudouHoje, LocalDate ultimoDia) {
        this(atual, melhor, estudouHoje, ultimoDia, 0, null);
    }

    public static SequenciaEstudo calcular(Collection<LocalDate> dias, LocalDate hoje) {
        TreeSet<LocalDate> estudados = new TreeSet<>(dias);
        estudados.removeIf(dia -> dia.isAfter(hoje));
        if (estudados.isEmpty()) return new SequenciaEstudo(0, 0, false, null);

        int corrente = 0;
        int melhor = 0;
        int folgas = 0;
        int rumoAFolga = 0;
        LocalDate folgaUsadaEm = null;
        for (LocalDate dia = estudados.first(); !dia.isAfter(hoje); dia = dia.plusDays(1)) {
            if (estudados.contains(dia)) {
                corrente++;
                melhor = Math.max(melhor, corrente);
                if (++rumoAFolga == DIAS_POR_FOLGA) {
                    rumoAFolga = 0;
                    folgas = Math.min(MAXIMO_FOLGAS, folgas + 1);
                }
            } else if (dia.equals(hoje)) {
                break;
            } else if (corrente > 0 && folgas > 0) {
                folgas--;
                folgaUsadaEm = dia;
            } else {
                corrente = 0;
                folgas = 0;
                rumoAFolga = 0;
                folgaUsadaEm = null;
            }
        }
        LocalDate ultimo = estudados.last();
        return new SequenciaEstudo(corrente, melhor, ultimo.equals(hoje), ultimo, folgas, folgaUsadaEm);
    }
}
