package com.dat.dateca.questoes.application;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/** Resposta de cada aluno à questão do dia, uma por dia. */
public interface RespostasDoDia {
    record Resposta(UUID questao, char alternativa, boolean acertou) {
    }

    Optional<Resposta> doDia(UUID aluno, LocalDate dia);

    /** @return falso se o aluno já tinha resposta no dia */
    boolean registrar(UUID aluno, LocalDate dia, Resposta resposta, LocalDateTime em);
}
