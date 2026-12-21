package com.dat.dateca.domain.question;

/** Respondida com 403. */
public class QuestaoAcessoNegadoException extends RuntimeException {
    public QuestaoAcessoNegadoException() {
        super("Você não tem permissão para acessar o banco de questões");
    }
}
