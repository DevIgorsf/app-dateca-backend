package com.dat.dateca.avaliacoes.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;

import java.util.UUID;

/**
 * Versão de uma prova e sua origem. {@code exameId} e {@code importacaoId} são nulos quando a prova não veio de
 * uma importação editável. {@code autor} é a conta do painel dona da prova, ou nulo.
 */
public record VersaoImportada(UUID provaId, int versao, boolean substituida, UUID exameId, UUID importacaoId,
                              Long autor) {
    public boolean importada() {
        return exameId != null;
    }

    /** A administração edita qualquer prova; o professor, só as próprias. */
    public boolean editavelPor(ContaAutenticada conta) {
        return conta.papel() == Papel.ADMIN
                || (conta.papel() == Papel.PROFESSOR && autor != null && autor == conta.contaId());
    }
}
