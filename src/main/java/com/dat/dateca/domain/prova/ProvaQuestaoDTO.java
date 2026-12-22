package com.dat.dateca.domain.prova;

import java.util.UUID;

public record ProvaQuestaoDTO(
        UUID id,
        String statement,
        String alternativeA,
        String alternativeB,
        String alternativeC,
        String alternativeD,
        String alternativeE,
        Character correctAnswer,
        String comment,
        int ordem,
        UUID bancoId
) {
    public ProvaQuestaoDTO(ProvaQuestao questao) {
        this(
                questao.getId(),
                questao.getStatement(),
                questao.getAlternativeA(),
                questao.getAlternativeB(),
                questao.getAlternativeC(),
                questao.getAlternativeD(),
                questao.getAlternativeE(),
                // O gabarito do banco só sai para quem responde, no encerramento: nem o autor o vê na montagem.
                questao.getBancoQuestaoId() == null ? questao.getCorrectAnswer() : null,
                questao.getBancoQuestaoId() == null ? questao.getComment() : null,
                questao.getOrdem(),
                questao.getBancoQuestaoId()
        );
    }
}
