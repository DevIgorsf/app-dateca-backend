package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.MensagemPush;
import com.dat.dateca.avisos.domain.Notificacao;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Caixas de avisos. A gravação descarta, sem erro, a chave que a caixa já tem, mesmo com várias instâncias. */
public interface RegistroNotificacoes {
    /** @return 1 se gravou, 0 se a caixa já tinha a chave */
    int gravar(Destinatario destinatario, Notificacao.Nova nova, boolean push, Instant agora);

    /**
     * Grava para todos os alunos menos {@code exceto}, numa só instrução.
     *
     * @param respeitarSilencio pula quem silenciou a categoria
     */
    int gravarParaTodosOsAlunos(UUID exceto, Notificacao.Nova nova, boolean push, boolean respeitarSilencio, Instant agora);

    /** As mais recentes primeiro. */
    List<Notificacao> listar(Destinatario destinatario, int limite);

    long naoLidas(Destinatario destinatario);

    /** Só marca a notificação da própria caixa. */
    int marcarLida(Destinatario destinatario, long id, Instant agora);

    int marcarTodasLidas(Destinatario destinatario, Instant agora);

    /** @return quantas notificações foram apagadas */
    int apagarAntigas(Instant lidasAntesDe, Instant naoLidasAntesDe);

    /**
     * Tira da fila do celular as notificações pendentes e as devolve; as criadas antes de {@code desde} saem da fila
     * sem envio. Cada notificação é devolvida a uma só instância.
     */
    List<MensagemPush> retirarPushPendentes(Instant desde, int limite);
}
