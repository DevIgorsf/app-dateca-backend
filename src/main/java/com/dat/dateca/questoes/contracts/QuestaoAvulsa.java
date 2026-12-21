package com.dat.dateca.questoes.contracts;

import java.util.List;

/** Questão cadastrada fora de provas. {@code alternativas} tem as cinco posições de A a E, nulas quando ausentes. */
public record QuestaoAvulsa(long id, String enunciado, List<String> alternativas, Character gabarito,
                            List<byte[]> imagens) {
}
