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

    /**
     * Pontos do ranking do mês e da liga da turma no período.
     *
     * @param primeiras questões respondidas pela primeira vez no período (cada questão pontua uma vez na vida)
     * @param acertosDePrimeira dessas, as acertadas
     * @param revisoes respostas de revisão do caderno no período
     * @param revisoesCertas dessas, as acertadas
     * @param dias dias com pelo menos uma questão respondida no período
     */
    record Pontos(UUID aluno, long primeiras, long acertosDePrimeira, long revisoes, long revisoesCertas, long dias) {
        public static final int ACERTO_DE_PRIMEIRA = 10;
        public static final int ERRO_DE_PRIMEIRA = 3;
        public static final int REVISAO_CERTA = 4;
        public static final int REVISAO_ERRADA = 1;
        public static final int DIA_DE_ESTUDO = 5;

        public long total() {
            return acertosDePrimeira * ACERTO_DE_PRIMEIRA + (primeiras - acertosDePrimeira) * ERRO_DE_PRIMEIRA
                    + revisoesCertas * REVISAO_CERTA + (revisoes - revisoesCertas) * REVISAO_ERRADA
                    + dias * DIA_DE_ESTUDO;
        }
    }

    /**
     * Pontos de cada aluno no período. A primeira resposta de cada questão (de prova, quiz ou simulado) conta uma vez,
     * no dia em que foi dada; provas criadas por alunos e provas com gabarito ainda retido em {@code hoje} ficam de
     * fora. Omite quem não pontuou.
     *
     * @param alunos {@code null} para todos os alunos
     */
    List<Pontos> pontos(Collection<UUID> alunos, LocalDate de, LocalDate ate, LocalDate hoje);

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
