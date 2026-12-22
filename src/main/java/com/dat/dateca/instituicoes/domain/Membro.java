package com.dat.dateca.instituicoes.domain;

import java.time.Instant;

/** Conta que aceitou um convite e ainda participa da instituição. */
public record Membro(long id, long instituicao, long conta, PapelNaInstituicao papel, String nome, String email, Instant entrouEm) {
    /** Como a pessoa deixou a instituição. */
    public enum Saida { SAIU, REMOVIDO }

    public String resumo() {
        return nome + " (" + email + ") como " + papel.rotulo();
    }
}
