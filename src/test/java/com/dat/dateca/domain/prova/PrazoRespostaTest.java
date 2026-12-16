package com.dat.dateca.domain.prova;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PrazoRespostaTest {

    private static final Instant INICIO = Instant.parse("2026-12-16T13:00:00Z");

    @Test
    void semDuracaoNuncaExpira() {
        PrazoResposta prazo = PrazoResposta.calcular(INICIO, null, Instant.parse("2026-12-16T14:00:00Z"));

        assertThat(prazo.limite()).isNull();
        assertThat(prazo.aceitaRespostas(INICIO.plusSeconds(365L * 24 * 3600))).isTrue();
    }

    @Test
    void limiteEInicioMaisDuracao() {
        assertThat(PrazoResposta.calcular(INICIO, 45, null).limite())
                .isEqualTo(Instant.parse("2026-12-16T13:45:00Z"));
    }

    @Test
    void encerramentoDaProvaCortaOTempo() {
        Instant fim = Instant.parse("2026-12-16T13:20:00Z");

        assertThat(PrazoResposta.calcular(INICIO, 45, fim).limite()).isEqualTo(fim);
        assertThat(PrazoResposta.calcular(INICIO, 10, fim).limite()).isEqualTo(INICIO.plusSeconds(600));
    }

    @Test
    void aceitaAteOFimDaTolerancia() {
        PrazoResposta prazo = PrazoResposta.calcular(INICIO, 10, null);
        Instant limite = INICIO.plusSeconds(600);

        assertThat(prazo.aceitaRespostas(limite)).isTrue();
        assertThat(prazo.aceitaRespostas(limite.plus(PrazoResposta.TOLERANCIA))).isTrue();
        assertThat(prazo.expirado(limite.plus(PrazoResposta.TOLERANCIA).plusMillis(1))).isTrue();
    }
}
