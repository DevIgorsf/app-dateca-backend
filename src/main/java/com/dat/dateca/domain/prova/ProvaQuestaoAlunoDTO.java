package com.dat.dateca.domain.prova;

import java.util.List;
import java.util.UUID;

public record ProvaQuestaoAlunoDTO(
        UUID id,
        String statement,
        String alternativeA,
        String alternativeB,
        String alternativeC,
        String alternativeD,
        String alternativeE,
        List<String> imagens,
        int ordem
) {
    public ProvaQuestaoAlunoDTO(ProvaQuestao questao, List<String> imagens) {
        this(
                questao.getId(),
                questao.getStatement(),
                questao.getAlternativeA(),
                questao.getAlternativeB(),
                questao.getAlternativeC(),
                questao.getAlternativeD(),
                questao.getAlternativeE(),
                imagens, questao.getOrdem()
        );
    }
}
