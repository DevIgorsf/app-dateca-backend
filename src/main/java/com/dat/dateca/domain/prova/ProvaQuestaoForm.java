package com.dat.dateca.domain.prova;

import jakarta.validation.constraints.AssertTrue;

import java.util.UUID;

/**
 * Questão digitada pelo autor, ou {@code bancoId} de uma questão do banco oficial. Com {@code bancoId}, o servidor
 * copia o conteúdo e o gabarito atuais do banco e ignora os outros campos.
 */
public record ProvaQuestaoForm(
        String statement,
        String alternativeA,
        String alternativeB,
        String alternativeC,
        String alternativeD,
        String alternativeE,
        Character correctAnswer,
        String comment,
        UUID bancoId
) {
    public ProvaQuestaoForm(String statement, String alternativeA, String alternativeB, String alternativeC,
                            String alternativeD, String alternativeE, Character correctAnswer, String comment) {
        this(statement, alternativeA, alternativeB, alternativeC, alternativeD, alternativeE, correctAnswer, comment, null);
    }

    @AssertTrue(message = "Preencha o enunciado, as cinco alternativas e o gabarito de cada questão digitada.")
    public boolean isCompleta() {
        return bancoId != null || (preenchido(statement) && preenchido(alternativeA) && preenchido(alternativeB)
                && preenchido(alternativeC) && preenchido(alternativeD) && preenchido(alternativeE)
                && correctAnswer != null);
    }

    private static boolean preenchido(String texto) {
        return texto != null && !texto.isBlank();
    }
}
