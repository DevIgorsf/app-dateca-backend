package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.AvisosDeProva;
import com.dat.dateca.avaliacoes.contracts.ProvaRespondidaEvent;
import com.dat.dateca.domain.prova.ProvaPublicadaEvent;
import com.dat.dateca.infra.job.AposCommit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Avisa depois do commit: um rollback não deixa aviso de algo que não aconteceu. */
@Component
@RequiredArgsConstructor
class AvisosDeProvaListener {
    private final AvisosDeProva avisos;
    private final AposCommit aposCommit;

    @TransactionalEventListener(fallbackExecution = true)
    void aoPublicarProva(ProvaPublicadaEvent evento) {
        aposCommit.executar("avisos da publicação da prova " + evento.provaId(),
                () -> avisos.avisarPublicacao(evento.provaId()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void aoResponderProva(ProvaRespondidaEvent evento) {
        aposCommit.executar("avisos de superação na prova " + evento.provaId(),
                () -> avisos.avisarSuperacaoNaProva(evento.provaId(), evento.studentId()));
        aposCommit.executar("aviso ao professor das respostas na prova " + evento.provaId(),
                () -> avisos.avisarRespostasNaAplicacao(evento.provaId()));
    }
}
