package com.dat.dateca.infra.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Liga as tarefas {@code @Scheduled}. Cada tarefa precisa ser segura com várias instâncias da API rodando ao mesmo
 * tempo (trava no banco ou chave única), porque não há eleição de líder.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
