package com.dat.dateca.shared.erro;

/** A conta não pode executar a ação. Respondida com 403. */
public class AcessoNegadoException extends RuntimeException {
    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
