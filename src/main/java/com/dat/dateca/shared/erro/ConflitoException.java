package com.dat.dateca.shared.erro;

/** O estado atual não admite a ação. Respondida com 409. */
public class ConflitoException extends RuntimeException {
    public ConflitoException(String mensagem) {
        super(mensagem);
    }
}
