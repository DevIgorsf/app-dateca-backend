package com.dat.dateca.domain.gamificacao;

import java.time.LocalDate;
import java.util.Collection;
import java.util.TreeSet;

/**
 * Sequência de dias seguidos com estudo, em dias de Brasília.
 *
 * <p>A sequência atual continua viva enquanto o aluno ainda pode estudar hoje: se estudou ontem e não hoje, ela vale
 * até a meia-noite. Se o último estudo foi anteontem ou antes, ela é zero.
 *
 * @param atual       dias seguidos terminando hoje (ou ontem, se ainda não estudou hoje)
 * @param melhor      maior sequência já feita
 * @param estudouHoje se já há resposta hoje
 * @param ultimoDia   último dia com estudo; nulo se nunca estudou
 */
public record SequenciaEstudo(int atual, int melhor, boolean estudouHoje, LocalDate ultimoDia) {

    public static SequenciaEstudo calcular(Collection<LocalDate> dias, LocalDate hoje) {
        TreeSet<LocalDate> ordenados = new TreeSet<>(dias);
        ordenados.removeIf(dia -> dia.isAfter(hoje));
        if (ordenados.isEmpty()) {
            return new SequenciaEstudo(0, 0, false, null);
        }

        int melhor = 0;
        int corrente = 0;
        LocalDate anterior = null;
        for (LocalDate dia : ordenados) {
            corrente = anterior != null && anterior.plusDays(1).equals(dia) ? corrente + 1 : 1;
            melhor = Math.max(melhor, corrente);
            anterior = dia;
        }

        LocalDate ultimo = ordenados.last();
        boolean estudouHoje = ultimo.equals(hoje);
        boolean viva = estudouHoje || ultimo.equals(hoje.minusDays(1));
        return new SequenciaEstudo(viva ? corrente : 0, melhor, estudouHoje, ultimo);
    }
}
