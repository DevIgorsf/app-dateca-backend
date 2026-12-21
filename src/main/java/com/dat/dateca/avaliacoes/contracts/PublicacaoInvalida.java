package com.dat.dateca.avaliacoes.contracts;

/** O conteúdo enviado não atende aos requisitos de publicação. Respondida com 400. */
public class PublicacaoInvalida extends RuntimeException {
    public PublicacaoInvalida(String message) {
        super(message);
    }
}
