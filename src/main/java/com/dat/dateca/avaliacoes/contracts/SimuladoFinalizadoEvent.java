package com.dat.dateca.avaliacoes.contracts;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Publicado na transação que finaliza o simulado.
 *
 * @param respostas resposta de cada questão que ainda existe; valor nulo = em branco
 */
public record SimuladoFinalizadoEvent(UUID simuladoId, UUID studentId, Map<UUID, Character> respostas,
                                      Instant finalizadoEm) {
}
