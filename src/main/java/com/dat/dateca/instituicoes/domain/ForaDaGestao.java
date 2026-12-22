package com.dat.dateca.instituicoes.domain;

/** A conta não participa como gestora de nenhuma instituição. */
public class ForaDaGestao extends RuntimeException {
    public ForaDaGestao() {
        super("Sua conta não gerencia nenhuma instituição. Peça um convite à administração.");
    }
}
