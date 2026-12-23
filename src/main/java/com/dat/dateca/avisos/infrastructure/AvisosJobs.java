package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.application.AvisosNoCelular;
import com.dat.dateca.avisos.application.LimpezaDeAvisos;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Envia ao celular a fila do push a cada poucos segundos e apaga as notificações vencidas a cada seis horas. As duas
 * tarefas são seguras com várias instâncias: a fila é reservada linha a linha e a limpeza é idempotente.
 */
@Component
@RequiredArgsConstructor
class AvisosJobs {
    private static final Logger log = LoggerFactory.getLogger(AvisosJobs.class);

    private final AvisosNoCelular celular;
    private final LimpezaDeAvisos limpeza;

    @Scheduled(fixedDelayString = "${dateca.avisos.push.intervalo:PT5S}", initialDelayString = "PT20S")
    void enviarAoCelular() {
        celular.entregarPendentes();
    }

    @Scheduled(fixedDelayString = "${dateca.avisos.limpeza.intervalo:PT6H}", initialDelayString = "PT3M")
    void limpar() {
        int apagadas = limpeza.limpar();
        if (apagadas > 0) log.info("Limpeza de avisos: {} notificações vencidas apagadas", apagadas);
    }
}
