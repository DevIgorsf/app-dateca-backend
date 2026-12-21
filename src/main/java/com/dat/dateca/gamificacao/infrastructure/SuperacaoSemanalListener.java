package com.dat.dateca.gamificacao.infrastructure;

import com.dat.dateca.aprendizado.contracts.DesempenhoRegistrado;
import com.dat.dateca.domain.gamificacao.SuperacaoSemanal;
import com.dat.dateca.infra.job.AposCommit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class SuperacaoSemanalListener {
    private final SuperacaoSemanal superacao;
    private final AposCommit aposCommit;

    @TransactionalEventListener(fallbackExecution = true)
    void aoRegistrarDesempenho(DesempenhoRegistrado evento) {
        evento.respostas().stream().collect(Collectors.groupingBy(DesempenhoRegistrado.Resposta::aluno))
                .forEach((aluno, respostas) -> aposCommit.executar("avisos de superação semanal do aluno " + aluno,
                        () -> superacao.avisar(aluno, respostas)));
    }
}
