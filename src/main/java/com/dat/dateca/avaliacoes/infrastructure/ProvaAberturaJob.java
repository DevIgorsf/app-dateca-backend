package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.AvisosDeProva;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Avisa quando uma prova agendada abre. Pode rodar em várias instâncias: cada prova é reivindicada em
 * {@code prova_abertura_notificada}, e só quem grava a linha envia.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "dateca.notificacoes.abertura.job.enabled", havingValue = "true", matchIfMissing = true)
class ProvaAberturaJob {

    private static final Logger log = LoggerFactory.getLogger(ProvaAberturaJob.class);

    private final AvisosDeProva avisos;

    @Scheduled(fixedDelayString = "${dateca.notificacoes.abertura.job.intervalo:PT1M}", initialDelayString = "PT45S")
    void avisarAberturas() {
        for (UUID provaId : avisos.provasRecemAbertas()) {
            try {
                int enviadas = avisos.avisarAbertura(provaId);
                if (enviadas > 0) {
                    log.info("Abertura da prova {} avisada a {} aluno(s)", provaId, enviadas);
                }
            } catch (RuntimeException e) {
                log.warn("Não foi possível avisar a abertura da prova {}", provaId, e);
            }
        }
    }
}
