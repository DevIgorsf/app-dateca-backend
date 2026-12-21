package com.dat.dateca.avaliacoes.contracts;

import java.util.List;
import java.util.UUID;

/** O que o aluno já respondeu. Avaliações define o que precisa e Aprendizado implementa. */
public interface HistoricoDeRespostas {
    record Resposta(UUID questao, boolean acertou) {
    }

    /** Todas as respostas dadas, de qualquer fonte, da mais antiga à mais recente. Em branco não conta. */
    List<Resposta> respostas(UUID aluno);
}
