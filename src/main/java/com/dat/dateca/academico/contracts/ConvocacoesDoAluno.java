package com.dat.dateca.academico.contracts;

import java.util.Set;
import java.util.UUID;

public interface ConvocacoesDoAluno {
    /** Provas para as quais o aluno está convocado por uma turma e não foi dispensado. */
    Set<UUID> provas(UUID aluno);
}
