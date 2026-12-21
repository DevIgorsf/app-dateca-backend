package com.dat.dateca.domain.prova;

/** Prova ou submissão inexistente para o pedido. Respondida com 404. */
public class ProvaNaoEncontradaException extends RuntimeException {
    public ProvaNaoEncontradaException(String message) {
        super(message);
    }
}
