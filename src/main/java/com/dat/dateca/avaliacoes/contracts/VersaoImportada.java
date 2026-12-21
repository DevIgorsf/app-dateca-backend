package com.dat.dateca.avaliacoes.contracts;

import java.util.UUID;

/**
 * Versão de uma prova e sua origem. {@code exameId} e {@code importacaoId} são nulos quando a prova não veio de
 * uma importação editável.
 */
public record VersaoImportada(UUID provaId, int versao, boolean substituida, UUID exameId, UUID importacaoId) {
    public boolean importada() {
        return exameId != null;
    }
}
