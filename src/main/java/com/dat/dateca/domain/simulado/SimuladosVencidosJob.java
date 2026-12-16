package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.prova.PrazoResposta;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;

/** Envia os simulados cujo tempo acabou com o navegador fechado. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "dateca.tentativas.job.enabled", havingValue = "true", matchIfMissing = true)
class SimuladosVencidosJob {

    private static final Logger log = LoggerFactory.getLogger(SimuladosVencidosJob.class);

    private final SimuladoService simuladoService;
    private final SimuladoRepository simulados;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${dateca.tentativas.job.intervalo:PT1M}", initialDelayString = "PT40S")
    void enviarVencidos() {
        for (UUID id : simulados.idsVencidos(clock.instant().minus(PrazoResposta.TOLERANCIA))) {
            try {
                simuladoService.finalizarSeVencido(id);
            } catch (RuntimeException e) {
                log.warn("Não foi possível enviar o simulado vencido {}", id, e);
            }
        }
    }
}
