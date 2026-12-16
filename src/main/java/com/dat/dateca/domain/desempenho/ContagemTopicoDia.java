package com.dat.dateca.domain.desempenho;

import java.time.LocalDate;

/** Respostas e acertos de um tópico num dia. */
public record ContagemTopicoDia(String topico, LocalDate dia, Long total, Long acertos) {
}
