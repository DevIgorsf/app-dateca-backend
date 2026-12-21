package com.dat.dateca.questoes.domain;

/** A operação não cabe no estado atual do segmento. */
public class ConflitoDeSegmento extends RuntimeException {
    public ConflitoDeSegmento(String motivo) {
        super(motivo);
    }
}
