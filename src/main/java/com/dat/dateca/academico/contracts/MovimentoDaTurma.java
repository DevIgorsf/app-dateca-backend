package com.dat.dateca.academico.contracts;

import java.time.LocalDateTime;

/** Entrada ou saída de um aluno. */
public record MovimentoDaTurma(String nome, boolean entrada, LocalDateTime data) {
}
