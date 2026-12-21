package com.dat.dateca.academico.contracts;

import java.time.LocalDate;
import java.util.UUID;

/** Turma. {@code convite} e {@code validade} são nulos sem convite aberto e na visão do aluno. */
public record TurmaDocente(UUID id, String nome, String disciplina, String periodo, boolean ativa,
                           String convite, LocalDate validade) {
}
