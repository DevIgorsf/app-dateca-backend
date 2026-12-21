package com.dat.dateca.avaliacoes.contracts;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Questão pronta para exibir ao aluno, sem o gabarito. As imagens vão embutidas em data URL. */
public record QuestaoDoAluno(UUID id, String statement, String alternativeA, String alternativeB, String alternativeC,
                             String alternativeD, String alternativeE, List<String> imagens, int ordem,
                             Map<Character, List<String>> imagensAlternativas, TextoBase sharedText) {
}
