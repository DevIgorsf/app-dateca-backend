package com.dat.dateca.domain.desempenho;

/** Onde a questão foi respondida. */
public enum FonteDesempenho {
    PROVA,
    /** Quiz aleatório ({@code QuestionService.answerQuestion}) com questão de prova. */
    QUIZ,
    SIMULADO,
    REVISAO
}
