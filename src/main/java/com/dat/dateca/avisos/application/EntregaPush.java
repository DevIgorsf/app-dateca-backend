package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.InscricaoPush;
import com.dat.dateca.avisos.domain.MensagemPush;

import java.util.Optional;

/** Envio ao serviço de push do navegador (Web Push com VAPID). */
public interface EntregaPush {
    enum Resultado {
        ENTREGUE,
        /** O navegador cancelou a inscrição: o endereço deve ser apagado. */
        EXPIRADA,
        FALHOU
    }

    /** Chave pública VAPID em base64url; vazia quando o push não foi configurado no servidor. */
    Optional<String> chavePublica();

    Resultado entregar(InscricaoPush inscricao, MensagemPush mensagem);
}
