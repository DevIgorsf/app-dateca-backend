package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.Convocacoes;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Lembra os convocados no último dia da prova. */
@Component
@RequiredArgsConstructor
class LembretePrazoJob {
    private final Convocacoes convocacoes;

    @Scheduled(fixedDelayString = "${dateca.turmas.lembrete:PT30M}", initialDelayString = "PT1M")
    void lembrar() {
        convocacoes.lembrar();
    }
}
