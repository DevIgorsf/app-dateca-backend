package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProvaStatusTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test
    void usaOFusoDeBrasiliaMesmoComORelogioEmUtc() {
        // 01:00 UTC do dia 16 ainda é 22:00 do dia 15 em Brasília: a prova que encerra no dia 15 está ativa.
        Clock utc = Clock.fixed(Instant.parse("2026-12-16T01:00:00Z"), ZoneOffset.UTC);
        Prova prova = prova(LocalDate.of(2026, 12, 15), false);

        assertThat(prova.getStatusCalculado(utc.withZone(SAO_PAULO))).isEqualTo("Ativo");
        assertThat(prova.getStatusCalculado(Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), SAO_PAULO)))
                .isEqualTo("Encerrado");
    }

    @Test
    void fimDoPeriodoEMeiaNoiteDeBrasilia() {
        assertThat(prova(LocalDate.of(2026, 12, 15), false).fimDoPeriodo())
                .isEqualTo(Instant.parse("2026-12-16T03:00:00Z"));
    }

    @Test
    void modoProvaSoLiberaGabaritoDepoisDoEncerramento() {
        Prova prova = prova(LocalDate.of(2026, 12, 15), true);

        assertThat(prova.isGabaritoDisponivel(Clock.fixed(Instant.parse("2026-12-15T20:00:00Z"), SAO_PAULO))).isFalse();
        assertThat(prova.isGabaritoDisponivel(Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), SAO_PAULO))).isTrue();
        assertThat(prova.getGabaritoLiberadoEm()).isEqualTo(LocalDateTime.of(2026, 12, 16, 0, 0));
        assertThat(prova(LocalDate.of(2026, 12, 15), false).getGabaritoLiberadoEm()).isNull();
    }

    private static Prova prova(LocalDate encerramento, boolean modoProva) {
        var questao = new ProvaQuestaoForm("Q", "a", "b", null, null, null, 'A', null);
        var form = new ProvaForm("Prova", null, "Geral", PointsEnum.EASY, null, List.of(questao),
                LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), encerramento, null, VisibilidadeProva.TODOS, null,
                30, modoProva);
        return new Prova(form, UUID.randomUUID(), true);
    }
}
