package com.dat.dateca.identidade.contracts;

/** A situação atual da conta não admite a ação pedida. */
public class TransicaoInvalida extends RuntimeException {
    public TransicaoInvalida(String motivo) {
        super(motivo);
    }
}
