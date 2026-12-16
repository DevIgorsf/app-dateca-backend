package com.dat.dateca.domain.desempenho;

import java.util.List;

/** Publicado na mesma transação em que as respostas são gravadas em {@code desempenho_questao}. */
public record DesempenhoRegistradoEvent(List<DesempenhoQuestao> linhas) {
}
