package com.dat.dateca.avaliacoes.contracts;

import java.util.UUID;

/**
 * Publicado depois de salvar a submissão, ainda dentro da transação que a gravou.
 * Listeners síncronos ({@code @EventListener}) gravam dados derivados de forma atômica; os que só reagem
 * (notificações) usam {@code @TransactionalEventListener} e rodam após o commit.
 */
public record ProvaRespondidaEvent(UUID submissaoId, UUID provaId, UUID studentId) {
}
