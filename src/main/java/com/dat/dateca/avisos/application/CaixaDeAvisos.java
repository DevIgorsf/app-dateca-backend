package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.Notificacao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/** Central de avisos de um destinatário: lista, contagem e leitura. Nenhum método alcança outra caixa. */
@Service
@RequiredArgsConstructor
public class CaixaDeAvisos {
    public static final int LIMITE_PADRAO = 20;
    public static final int LIMITE_MAXIMO = 50;

    private final RegistroNotificacoes registro;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<Notificacao> listar(Destinatario destinatario, Integer limite) {
        int tamanho = limite == null ? LIMITE_PADRAO : Math.max(1, Math.min(LIMITE_MAXIMO, limite));
        return registro.listar(destinatario, tamanho);
    }

    @Transactional(readOnly = true)
    public long naoLidas(Destinatario destinatario) {
        return registro.naoLidas(destinatario);
    }

    /** O id de outra caixa, ou de uma notificação que não existe, não muda nada e não revela se ela existe. */
    @Transactional
    public void marcarLida(Destinatario destinatario, long id) {
        registro.marcarLida(destinatario, id, clock.instant());
    }

    @Transactional
    public void marcarTodasLidas(Destinatario destinatario) {
        registro.marcarTodasLidas(destinatario, clock.instant());
    }
}
