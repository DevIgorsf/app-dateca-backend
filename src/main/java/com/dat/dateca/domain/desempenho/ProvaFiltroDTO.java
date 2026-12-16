package com.dat.dateca.domain.desempenho;

import java.util.UUID;

/** Prova oferecida como filtro na visão da turma. */
public record ProvaFiltroDTO(UUID id, String titulo, String disciplina) {
}
