package com.dat.dateca.domain.caderno;

import java.util.List;

/**
 * @param total quantas revisões vencem hoje; {@code itens} traz no máximo as primeiras 50
 */
public record RevisoesHojeDTO(long total, List<RevisaoDTO> itens) {
}
