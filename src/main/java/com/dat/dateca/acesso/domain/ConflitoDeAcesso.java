package com.dat.dateca.acesso.domain;

/** A mudança não cabe no estado atual do plano ou da conta. A mensagem é mostrada ao administrador. */
public class ConflitoDeAcesso extends RuntimeException {
    public ConflitoDeAcesso(String motivo) {
        super(motivo);
    }
}
