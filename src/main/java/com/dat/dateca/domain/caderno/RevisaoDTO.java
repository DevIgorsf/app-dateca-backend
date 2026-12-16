package com.dat.dateca.domain.caderno;

import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;

import java.util.UUID;

/** Questão para revisar, sem o gabarito. */
public record RevisaoDTO(
        UUID itemId,
        ProvaQuestaoAlunoDTO questao,
        String topico,
        String origem,
        int caixa,
        int erros
) {
}
