package com.dat.dateca.domain.notificacao;

import java.time.Instant;

public record NotificacaoDTO(Long id, TipoNotificacao tipo, String titulo, String mensagem, String link,
                             Instant criadaEm, boolean lida) {

    static NotificacaoDTO de(Notificacao n) {
        return new NotificacaoDTO(n.getId(), n.getTipo(), n.getTitulo(), n.getMensagem(), n.getLink(),
                n.getCriadaEm(), n.getLidaEm() != null);
    }
}
