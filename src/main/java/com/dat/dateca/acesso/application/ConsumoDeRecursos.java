package com.dat.dateca.acesso.application;

import com.dat.dateca.acesso.domain.Recurso;

import java.time.Instant;
import java.util.Map;

/**
 * Consumo de cada recurso, contado nos registros que os módulos já gravam. Nada é reservado: a política está em
 * observação e não nega operações.
 */
public interface ConsumoDeRecursos {
    /** Operações da conta desde {@code inicio}. Nulo conta tudo. */
    long da(long usuario, Recurso recurso, Instant inicio);

    /** Consumo de todas as contas que usaram o recurso desde {@code inicio}. */
    Map<Long, Long> porConta(Recurso recurso, Instant inicio);
}
