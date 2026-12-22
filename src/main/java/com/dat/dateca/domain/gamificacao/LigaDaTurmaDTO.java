package com.dat.dateca.domain.gamificacao;

import java.util.List;
import java.util.UUID;

/**
 * Liga semanal da turma: os pontos da semana dos alunos matriculados. {@code turmas} lista as turmas do aluno para a
 * troca; {@code turma} e {@code ranking} são nulos quando ele não está em nenhuma.
 */
public record LigaDaTurmaDTO(List<Turma> turmas, Turma turma, RankingDePontosDTO ranking) {

    public record Turma(UUID id, String nome) {
    }
}
