package com.dat.dateca.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Relógio da aplicação no fuso dos alunos. Código novo recebe este {@link Clock} em vez de chamar
 * {@code now()} sem argumento, para não depender do fuso da JVM (UTC no container) e para os testes
 * poderem fixar o horário.
 */
@Configuration
public class ClockConfig {

    public static final ZoneId FUSO = com.dat.dateca.shared.tempo.Fuso.ALUNOS;

    @Bean
    public Clock clock() {
        return Clock.system(FUSO);
    }
}
