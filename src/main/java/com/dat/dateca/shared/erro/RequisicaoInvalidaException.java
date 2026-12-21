package com.dat.dateca.shared.erro;

/** O pedido não atende a uma regra. Respondida com 400. */
public class RequisicaoInvalidaException extends RuntimeException {
    public RequisicaoInvalidaException(String mensagem) {
        super(mensagem);
    }
}
