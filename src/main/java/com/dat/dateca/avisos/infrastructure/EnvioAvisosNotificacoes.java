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
    public int enviar(Collection<UUID> alunos, Aviso aviso) {
        return notificacoes.enviar(alunos, converter(aviso));
    }

    @Override
    public int enviarATodos(UUID exceto, Aviso aviso) {
        return notificacoes.enviarATodos(exceto, converter(aviso));
    }

    private static NovaNotificacao converter(Aviso aviso) {
        return new NovaNotificacao(TipoNotificacao.valueOf(aviso.categoria().name()), aviso.titulo(),
                aviso.mensagem(), aviso.link(), aviso.chave());
    }
}
