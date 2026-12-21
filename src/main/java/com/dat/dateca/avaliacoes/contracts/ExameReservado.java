package com.dat.dateca.avaliacoes.contracts;

import java.util.UUID;

/** Exame do acervo bloqueado para receber uma atividade. {@code atividadeId} é nulo se ainda não houver uma. */
public record ExameReservado(UUID importacaoId, UUID atividadeId) {
}
