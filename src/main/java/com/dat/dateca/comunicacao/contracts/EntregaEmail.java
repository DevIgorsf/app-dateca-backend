package com.dat.dateca.comunicacao.contracts;

public interface EntregaEmail {
    /** Entrega síncrona. Uma exceção indica que o servidor de e-mail não aceitou a mensagem. */
    void enviar(Email email);
}
