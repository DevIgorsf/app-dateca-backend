package com.dat.dateca.infra.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Efeitos secundários executados depois do commit de quem publicou o fato. A transação confirmada ainda está ligada
 * à thread, por isso cada tarefa abre a sua. Uma falha fica no log e não desfaz nem interrompe a ação original.
 */
@Component
public class AposCommit {
    private static final Logger log = LoggerFactory.getLogger(AposCommit.class);

    private final TransactionTemplate novaTransacao;

    public AposCommit(PlatformTransactionManager transacoes) {
        novaTransacao = new TransactionTemplate(transacoes);
        novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void executar(String descricao, Runnable tarefa) {
        try {
            novaTransacao.executeWithoutResult(status -> tarefa.run());
        } catch (RuntimeException e) {
            log.warn("Não foi possível concluir depois do commit: {}", descricao, e);
        }
    }
}
