package com.dat.dateca.avisos.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * Quanto tempo uma notificação fica na caixa. Lida, 90 dias; não lida, 180, para quem ficou longe ainda ver o que
 * perdeu. O push pendente vale por pouco tempo: um convite de duelo de meia hora atrás já não serve.
 */
public final class Retencao {
    public static final Duration LIDAS = Duration.ofDays(90);
    public static final Duration NAO_LIDAS = Duration.ofDays(180);
    public static final Duration PUSH = Duration.ofMinutes(10);

    private Retencao() {}

    public static Instant lidasAntesDe(Instant agora) {
        return agora.minus(LIDAS);
    }

    public static Instant naoLidasAntesDe(Instant agora) {
        return agora.minus(NAO_LIDAS);
    }

    public static Instant pushDesde(Instant agora) {
        return agora.minus(PUSH);
    }
}
