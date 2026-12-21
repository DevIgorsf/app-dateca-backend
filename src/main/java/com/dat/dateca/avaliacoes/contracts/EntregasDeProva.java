package com.dat.dateca.avaliacoes.contracts;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EntregasDeProva {
    Optional<EntregaDeProva> entrega(UUID submissao);

    /** Identificadores das entregas posteriores a {@code cursor}, em ordem. Cursor nulo começa do início. */
    List<UUID> depoisDe(UUID cursor, int limite);
}
