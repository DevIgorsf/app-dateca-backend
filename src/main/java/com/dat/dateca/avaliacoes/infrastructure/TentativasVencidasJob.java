package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.prova.PrazoResposta;
import com.dat.dateca.domain.prova.ProvaTentativaRepository;
import com.dat.dateca.operacao.contracts.RegistroOperacao;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;

/**
 * Envia as provas cujo tempo acabou com o navegador fechado. As abertas são enviadas pelo próprio navegador, ou
 * pelo servidor na próxima vez que o aluno abre a prova ou o resultado.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "dateca.tentativas.job.enabled", havingValue = "true", matchIfMissing = true)
class TentativasVencidasJob {

    private static final Logger log = LoggerFactory.getLogger(TentativasVencidasJob.class);

    private final TentativasProva tentativas;
    private final ProvaTentativaRepository tentativaRepository;
    private final Clock clock;
    private final RegistroOperacao operacao;

    @Scheduled(fixedDelayString = "${dateca.tentativas.job.intervalo:PT1M}", initialDelayString = "PT30S")
    void enviarVencidas() {
        int enviadas = 0;
        for (UUID id : tentativaRepository.idsVencidas(clock.instant().minus(PrazoResposta.TOLERANCIA))) {
            try {
                if (tentativas.finalizarSeVencida(id)) {
                    enviadas++;
                }
            } catch (RuntimeException e) {
                log.warn("Não foi possível enviar a tentativa vencida {}", id, e);
            }
        }
        operacao.tarefaConcluida();
        if (enviadas > 0) {
            log.info("{} prova(s) enviada(s) automaticamente pelo fim do tempo", enviadas);
        }
    }
}
