package com.dat.dateca.domain.desempenho;

import java.util.UUID;

public record ContagemAluno(UUID studentId, Long respondidas, Long acertos) {
}
