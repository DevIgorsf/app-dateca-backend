package com.dat.dateca.gamificacao.infrastructure;

import com.dat.dateca.gamificacao.application.RelatorioSemanal;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Confere a cada meia hora se o relatório semanal dos gestores já saiu. Desligado por padrão, para o ambiente de
 * desenvolvimento não mandar e-mails: ligue com {@code DATECA_RELATORIO_SEMANAL=true}.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "DATECA_RELATORIO_SEMANAL", havingValue = "true")
class RelatorioSemanalJob {
    private final RelatorioSemanal relatorio;

    @Scheduled(fixedDelayString = "${dateca.gestao.relatorio:PT30M}", initialDelayString = "PT2M")
    void enviar() {
        relatorio.enviarSemanaPassada();
    }
}
