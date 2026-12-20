package com.dat.dateca.suporte.domain;

/** O atendimento não pode prosseguir com os dados exibidos na ficha. */
public class ConflitoAtendimento extends RuntimeException {
    public ConflitoAtendimento(String motivo) {
        super(motivo);
    }
}
