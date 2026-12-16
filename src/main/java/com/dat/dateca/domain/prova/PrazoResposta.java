package com.dat.dateca.domain.prova;

import java.time.Duration;
import java.time.Instant;

/**
 * Prazo de uma tentativa cronometrada (prova ou simulado), sempre calculado no servidor.
 *
 * @param limite instante em que o tempo acaba; nulo quando não há limite de tempo
 */
public record PrazoResposta(Instant limite) {

    /** Folga para a latência do envio feito pelo navegador quando o cronômetro zera. */
    public static final Duration TOLERANCIA = Duration.ofSeconds(30);

    public static final PrazoResposta SEM_LIMITE = new PrazoResposta(null);

    /**
     * @param fimDoPeriodo quando a prova encerra; a tentativa não passa desse instante. Nulo = sem encerramento.
     */
    public static PrazoResposta calcular(Instant iniciadoEm, Integer duracaoMinutos, Instant fimDoPeriodo) {
        if (duracaoMinutos == null) {
            return SEM_LIMITE;
        }
        Instant limite = iniciadoEm.plus(Duration.ofMinutes(duracaoMinutos));
        if (fimDoPeriodo != null && fimDoPeriodo.isBefore(limite)) {
            limite = fimDoPeriodo;
        }
        return new PrazoResposta(limite);
    }

    /** Respostas enviadas até {@code limite + TOLERANCIA} são aceitas. */
    public boolean aceitaRespostas(Instant agora) {
        return limite == null || !agora.isAfter(limite.plus(TOLERANCIA));
    }

    public boolean expirado(Instant agora) {
        return !aceitaRespostas(agora);
    }
}
