package com.dat.dateca.domain.prova;

/** Texto e gabarito que uma cópia nova deve usar, considerando as correções publicadas depois da aplicação. */
public interface CorrecoesPublicadas {
    record Conteudo(String texto, Character correta) {
    }

    /** @throws ProvaInvalidaException se a questão foi anulada e não recebeu um gabarito novo */
    Conteudo paraCopia(ProvaQuestao questao);
}
