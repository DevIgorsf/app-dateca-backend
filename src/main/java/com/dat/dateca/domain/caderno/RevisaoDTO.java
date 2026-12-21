package com.dat.dateca.domain.caderno;

import com.dat.dateca.avaliacoes.contracts.QuestaoDoAluno;

import java.util.UUID;

/** Questão para revisar, sem o gabarito. */
public record RevisaoDTO(
        UUID itemId,
        QuestaoDoAluno questao,
        String topico,
        String origem,
        int caixa,
        int erros
) {
}
