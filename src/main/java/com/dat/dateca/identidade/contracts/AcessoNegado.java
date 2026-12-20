package com.dat.dateca.identidade.contracts;

/** Conta inexistente, administradora ou fora do alcance de quem pediu a ação. */
public class AcessoNegado extends RuntimeException {
    public AcessoNegado() {
        super("Ação não permitida para esta conta.");
    }
}
