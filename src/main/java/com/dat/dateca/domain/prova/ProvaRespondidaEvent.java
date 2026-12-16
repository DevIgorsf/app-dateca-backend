package com.dat.dateca.domain.prova;

import java.util.UUID;

/**
 * Publicado por {@link ProvaService#responder} depois de salvar a submissão, ainda dentro da transação.
 * Listeners síncronos ({@code @EventListener}) gravam dados derivados de forma atômica; os que só reagem
 * (notificações) usam {@code @TransactionalEventListener} e rodam após o commit.
 */
public record ProvaRespondidaEvent(UUID submissaoId, UUID provaId, UUID studentId) {
}
