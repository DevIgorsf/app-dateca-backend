package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.Retencao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** Apaga as notificações vencidas pela {@link Retencao}. Idempotente: várias instâncias podem rodar juntas. */
@Service
@RequiredArgsConstructor
public class LimpezaDeAvisos {
    private final RegistroNotificacoes registro;
    private final Clock clock;

    @Transactional
    public int limpar() {
        Instant agora = clock.instant();
        return registro.apagarAntigas(Retencao.lidasAntesDe(agora), Retencao.naoLidasAntesDe(agora));
    }
}
