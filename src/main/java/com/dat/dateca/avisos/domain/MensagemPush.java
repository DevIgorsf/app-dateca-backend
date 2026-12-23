package com.dat.dateca.avisos.domain;

import java.util.UUID;

/**
 * Notificação que aguarda envio ao celular do aluno. {@code tag} agrupa no aparelho as mensagens da mesma chave, para
 * um reenvio substituir a anterior em vez de empilhar.
 */
public record MensagemPush(long notificacao, UUID aluno, Categoria categoria, String titulo, String mensagem,
                           String link, String tag) {
}
