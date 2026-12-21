package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.domain.question.TaxonomiaService;
import com.dat.dateca.questoes.contracts.Classificacoes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class ClassificacoesDaTaxonomia implements Classificacoes {
    private final TaxonomiaService taxonomia;

    @Override
    public Map<UUID, Classificacao> atuais(Collection<UUID> questoes) {
        Map<UUID, Classificacao> atuais = new HashMap<>();
        taxonomia.atuais(questoes).forEach((id, c) -> atuais.put(id, new Classificacao(c.getDisciplina(),
                c.getEspecialidade(), c.getAssunto(), c.getTopico(),
                c.getVersao(), c.getDisciplinaId(), c.getEspecialidadeId(), c.getAssuntoId())));
        return atuais;
    }

    @Override
    public void copiar(String origem, UUID destino) {
        taxonomia.copiar(origem, destino);
    }
}
