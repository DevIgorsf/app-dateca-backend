package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.domain.notificacao.Notificacoes;
import com.dat.dateca.domain.notificacao.NovaNotificacao;
import com.dat.dateca.domain.notificacao.TipoNotificacao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class EnvioAvisosNotificacoes implements EnvioAvisos {
    private final Notificacoes notificacoes;

    @Override
    public void enviar(Collection<UUID> alunos, Aviso aviso) {
        var tipo = switch (aviso.categoria()) {
            case REVISAO_PUBLICADA -> TipoNotificacao.REVISAO_PUBLICADA;
        };
        notificacoes.enviar(alunos, new NovaNotificacao(tipo, aviso.titulo(), aviso.mensagem(), aviso.link(), aviso.chave()));
    }
}
