package com.dat.dateca.domain.gamificacao;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Ranking por pontos num período: o mês, para todos os alunos, ou a semana, para a liga da turma. Quem saiu do
 * ranking só aparece para si mesmo. {@code voce} repete a linha do aluno, mesmo quando ela fica fora das primeiras.
 */
public record RankingDePontosDTO(LocalDate inicio, LocalDate fim, List<Linha> linhas, Linha voce) {

    /**
     * @param primeiras questões respondidas pela primeira vez no período
     * @param acertosDePrimeira dessas, as acertadas
     * @param revisoes revisões do caderno no período
     * @param dias dias de estudo no período
     */
    public record Linha(int posicao, UUID studentId, String nome, long pontos, long primeiras,
                        long acertosDePrimeira, long revisoes, long dias, boolean voce) {
    }
}
