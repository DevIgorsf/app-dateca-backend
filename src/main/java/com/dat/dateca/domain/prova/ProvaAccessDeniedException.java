package com.dat.dateca.domain.prova;

public class ProvaAccessDeniedException extends RuntimeException {
    public ProvaAccessDeniedException() {
        this("Você não tem permissão para acessar esta prova");
    }

    public ProvaAccessDeniedException(String message) {
        super(message);
    }
}
