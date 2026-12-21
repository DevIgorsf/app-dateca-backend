package com.dat.dateca.aprendizado.contracts;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Números do histórico de estudo. Os dias são do calendário de Brasília. */
public interface EstudoDoAluno {
    record Periodo(UUID aluno, long respondidas, long acertos) {
    }

    /**
     * @param gabaritou acertou por inteiro uma prova com o mínimo de questões pedido e gabarito já liberado
     * @param dominadas questões que saíram do caderno de erros
     */
    record Totais(long respondidas, long provas, long simulados, long revisoes, boolean gabaritou, long dominadas) {
    }

    /** Dias, sem ordem definida, em que o aluno respondeu ao menos uma questão. */
    List<LocalDate> diasDeEstudo(UUID aluno);

    long respondidas(UUID aluno, LocalDate de, LocalDate ate);

    Totais totais(UUID aluno, LocalDate hoje, long minimoGabarito);

    /**
     * Respostas e acertos no período, sem revisões e sem provas cujo gabarito ainda está retido em {@code hoje}.
     * Omite quem não respondeu nada.
     */
    List<Periodo> noPeriodo(Collection<UUID> alunos, LocalDate de, LocalDate ate, LocalDate hoje);

    /** Acertos do aluno pelo mesmo critério de {@link #noPeriodo}, sem contar as respostas indicadas. */
    long acertosExceto(UUID aluno, LocalDate de, LocalDate ate, LocalDate hoje, Collection<UUID> respostas);
}
