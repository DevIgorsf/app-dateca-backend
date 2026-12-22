package com.dat.dateca.gamificacao.application;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/** Meta semanal coletiva que o professor definiu para a turma. */
public interface MetasDasTurmas {
    Optional<Integer> questoes(UUID turma);

    void definir(UUID turma, int questoes, long autor, LocalDateTime em);
}
