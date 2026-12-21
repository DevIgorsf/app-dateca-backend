package com.dat.dateca.questoes.contracts;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface Classificacoes {
    record Classificacao(String disciplina, String especialidade, String assunto, String topico, long versao, Long disciplinaId, Long especialidadeId,
                         Long assuntoId) {
    }

    /** Classificação atual das questões de prova, depois das mesclas da taxonomia. */
    Map<UUID, Classificacao> atuais(Collection<UUID> questoes);

    /** Copia a ficha editorial, sem a resolução, para uma questão nova. */
    void copiar(String origem, UUID destino);
}
