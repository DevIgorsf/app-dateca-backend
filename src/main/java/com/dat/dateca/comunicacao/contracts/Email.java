package com.dat.dateca.comunicacao.contracts;

public record Email(String destino, String assunto, String corpo) {
    @Override
    public String toString() {
        return "Email[assunto=" + assunto + "]";
    }
}
