package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.avaliacoes.contracts.HistoricoDeRespostas;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class HistoricoDeRespostasJpa implements HistoricoDeRespostas {
    private final DesempenhoQuestaoRepository desempenho;

    @Override
    public List<Resposta> respostas(UUID aluno) {
        return desempenho.respostas(aluno);
    }
}
