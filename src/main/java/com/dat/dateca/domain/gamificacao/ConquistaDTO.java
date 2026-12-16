package com.dat.dateca.domain.gamificacao;

import java.time.Instant;

/** @param desbloqueadaEm nulo enquanto bloqueada */
public record ConquistaDTO(String codigo, String titulo, String descricao, String icone, Instant desbloqueadaEm) {
}
