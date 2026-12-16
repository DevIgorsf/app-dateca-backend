package com.dat.dateca.domain.notificacao;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.UUID;

/**
 * Grava notificações com {@code INSERT IGNORE}: a chave única (destinatario_id, chave_dedup) descarta a repetição
 * sem erro e sem derrubar a transação, inclusive quando duas instâncias tentam gravar a mesma notificação.
 */
@Component
@RequiredArgsConstructor
public class Notificacoes {

    private static final String COLUNAS =
            "INSERT IGNORE INTO notificacao (destinatario_id, tipo, titulo, mensagem, link, chave_dedup, criada_em) ";

    private final EntityManager entityManager;
    private final Clock clock;

    /** @return 1 se gravou, 0 se o aluno já tinha essa notificação */
    @Transactional
    public int enviar(UUID destinatario, NovaNotificacao n) {
        return entityManager.createNativeQuery(COLUNAS + "VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)")
                .setParameter(1, destinatario)
                .setParameter(2, n.tipo().name())
                .setParameter(3, n.titulo())
                .setParameter(4, n.mensagem())
                .setParameter(5, n.link())
                .setParameter(6, n.chaveDedup())
                .setParameter(7, clock.instant())
                .executeUpdate();
    }

    /** Envia a todos os alunos, menos {@code exceto}, numa só instrução. */
    @Transactional
    public int enviarATodos(UUID exceto, NovaNotificacao n) {
        return entityManager.createNativeQuery(COLUNAS + "SELECT s.id, ?1, ?2, ?3, ?4, ?5, ?6 FROM student s WHERE s.id <> ?7")
                .setParameter(1, n.tipo().name())
                .setParameter(2, n.titulo())
                .setParameter(3, n.mensagem())
                .setParameter(4, n.link())
                .setParameter(5, n.chaveDedup())
                .setParameter(6, clock.instant())
                .setParameter(7, exceto)
                .executeUpdate();
    }

    @Transactional
    public int enviar(Collection<UUID> destinatarios, NovaNotificacao n) {
        int gravadas = 0;
        for (UUID destinatario : destinatarios) {
            gravadas += enviar(destinatario, n);
        }
        return gravadas;
    }
}
