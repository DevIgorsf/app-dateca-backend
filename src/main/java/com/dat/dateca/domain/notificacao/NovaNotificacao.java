package com.dat.dateca.domain.notificacao;

/** Conteúdo de uma notificação ainda sem destinatário. */
public record NovaNotificacao(TipoNotificacao tipo, String titulo, String mensagem, String link, String chaveDedup) {
}
