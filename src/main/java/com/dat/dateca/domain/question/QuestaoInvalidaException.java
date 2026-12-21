package com.dat.dateca.domain.question;

/** Respondida com 400. */
public class QuestaoInvalidaException extends RuntimeException {
    public QuestaoInvalidaException(String message) {
        super(message);
    }
}
