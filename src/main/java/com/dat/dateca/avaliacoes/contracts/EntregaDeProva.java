package com.dat.dateca.avaliacoes.contracts;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Prova entregue por um aluno.
 *
 * @param respostas alternativa marcada por questão; nula ou ausente quando ficou em branco
 * @param questoes  questões atuais da prova, na ordem
 */
public record EntregaDeProva(UUID id, UUID alunoId, Instant respondidoEm, Map<UUID, Character> respostas,
                             List<QuestaoAplicada> questoes) {
}
