package com.dat.dateca.domain.notificacao;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoRegistradoEvent;
import com.dat.dateca.domain.prova.ProvaPublicadaEvent;
import com.dat.dateca.domain.prova.ProvaRespondidaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Gera as notificações a partir dos eventos de domínio, depois do commit: um rollback não deixa aviso de algo que
 * não aconteceu, e uma falha aqui não desfaz a ação do aluno, só fica no log.
 */
@Component
class NotificacaoListener {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoListener.class);

    private final AvisosService avisos;
    /**
     * Depois do commit, a transação de quem publicou ainda está ligada à thread: {@code REQUIRES_NEW} garante que as
     * notificações sejam gravadas numa transação própria.
     */
    private final TransactionTemplate novaTransacao;

    NotificacaoListener(AvisosService avisos, PlatformTransactionManager transacoes) {
        this.avisos = avisos;
        this.novaTransacao = new TransactionTemplate(transacoes);
        this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(fallbackExecution = true)
    void aoPublicarProva(ProvaPublicadaEvent evento) {
        executar("publicação da prova " + evento.provaId(), () -> avisos.avisarPublicacao(evento.provaId()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void aoResponderProva(ProvaRespondidaEvent evento) {
        executar("superação na prova " + evento.provaId(),
                () -> avisos.avisarSuperacaoNaProva(evento.provaId(), evento.studentId()));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void aoRegistrarDesempenho(DesempenhoRegistradoEvent evento) {
        Map<UUID, List<DesempenhoQuestao>> porAluno = evento.linhas().stream()
                .collect(Collectors.groupingBy(DesempenhoQuestao::getStudentId));
        porAluno.forEach((aluno, linhas) -> executar("superação na semana do aluno " + aluno,
                () -> avisos.avisarSuperacaoNaSemana(aluno, linhas)));
    }

    private void executar(String descricao, Runnable acao) {
        try {
            novaTransacao.executeWithoutResult(status -> acao.run());
        } catch (RuntimeException e) {
            log.warn("Não foi possível gerar as notificações de {}", descricao, e);
        }
    }
}
