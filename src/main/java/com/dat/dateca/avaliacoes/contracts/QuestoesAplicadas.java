package com.dat.dateca.avaliacoes.contracts;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface QuestoesAplicadas {
    /** Omite as questões que não existem mais. */
    Map<UUID, QuestaoAplicada> porIds(Collection<UUID> questoes);

    default Optional<QuestaoAplicada> porId(UUID questao) {
        return Optional.ofNullable(porIds(java.util.List.of(questao)).get(questao));
    }

    /** Uma questão qualquer copiada da mesma origem. */
    Optional<QuestaoAplicada> porOrigem(UUID origem);

    Optional<QuestaoDoAluno> paraAluno(UUID questao);
}
