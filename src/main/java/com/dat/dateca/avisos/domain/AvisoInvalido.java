package com.dat.dateca.avisos.domain;

/** O pedido não cabe nas regras dos avisos. A mensagem é mostrada a quem pediu. */
public class AvisoInvalido extends RuntimeException {
    public AvisoInvalido(String motivo) {
        super(motivo);
    }
}
