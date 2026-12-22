package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.avaliacoes.contracts.QuestaoAplicada;
import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SequenciaEstudoTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 16);

    @Test
    void semEstudoNenhumTudoZero() {
        assertThat(SequenciaEstudo.calcular(List.of(), HOJE)).isEqualTo(new SequenciaEstudo(0, 0, false, null));
    }

    @Test
    void contaDiasSeguidosTerminandoHoje() {
        var sequencia = SequenciaEstudo.calcular(List.of(HOJE, HOJE.minusDays(1), HOJE.minusDays(2)), HOJE);

        assertThat(sequencia.atual()).isEqualTo(3);
        assertThat(sequencia.estudouHoje()).isTrue();
    }

    @Test
    void continuaVivaAteAMeiaNoiteSeEstudouOntem() {
        var sequencia = SequenciaEstudo.calcular(List.of(HOJE.minusDays(1), HOJE.minusDays(2)), HOJE);

        assertThat(sequencia.atual()).isEqualTo(2);
        assertThat(sequencia.estudouHoje()).isFalse();
    }

    @Test
    void quebraQuandoPulaUmDiaMasGuardaAMelhor() {
        var dias = List.of(HOJE.minusDays(2), HOJE.minusDays(5), HOJE.minusDays(6), HOJE.minusDays(7),
                HOJE.minusDays(8));

        var sequencia = SequenciaEstudo.calcular(dias, HOJE);

        assertThat(sequencia.atual()).isZero();
        assertThat(sequencia.melhor()).isEqualTo(4);
        assertThat(sequencia.ultimoDia()).isEqualTo(HOJE.minusDays(2));
    }

    @Test
    void seteDiasSeguidosGanhamUmaFolgaQueCobreUmDiaSemEstudo() {
        var dias = new java.util.ArrayList<LocalDate>();
        for (int i = 9; i >= 3; i--) dias.add(HOJE.minusDays(i));
        dias.add(HOJE.minusDays(1));

        var sequencia = SequenciaEstudo.calcular(dias, HOJE);

        assertThat(sequencia.atual()).as("o dia de folga não conta como estudado").isEqualTo(8);
        assertThat(sequencia.folgas()).isZero();
        assertThat(sequencia.folgaUsadaEm()).isEqualTo(HOJE.minusDays(2));
    }

    @Test
    void semFolgaQuebraEZeraAsFolgas() {
        var dias = new java.util.ArrayList<LocalDate>();
        for (int i = 12; i >= 6; i--) dias.add(HOJE.minusDays(i));
        dias.add(HOJE.minusDays(3));

        var sequencia = SequenciaEstudo.calcular(dias, HOJE);

        assertThat(sequencia.atual()).as("gastou a folga no dia -5 e quebrou no -4").isZero();
        assertThat(sequencia.melhor()).isEqualTo(7);
        assertThat(sequencia.folgas()).isZero();
        assertThat(sequencia.folgaUsadaEm()).isNull();
    }

    @Test
    void acumulaNoMaximoDuasFolgasEHojeAindaNaoEFalta() {
        var dias = new java.util.ArrayList<LocalDate>();
        for (int i = 21; i >= 1; i--) dias.add(HOJE.minusDays(i));

        var sequencia = SequenciaEstudo.calcular(dias, HOJE);

        assertThat(sequencia.atual()).isEqualTo(21);
        assertThat(sequencia.folgas()).isEqualTo(SequenciaEstudo.MAXIMO_FOLGAS);
        assertThat(sequencia.folgaUsadaEm()).isNull();
    }

    @Test
    void atravessaViradaDeMesEAnoEIgnoraRepetidosEFuturos() {
        LocalDate primeiro = LocalDate.of(2027, 1, 1);
        var dias = List.of(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 31), primeiro, primeiro,
                primeiro.plusDays(1));

        assertThat(SequenciaEstudo.calcular(dias, primeiro).atual()).isEqualTo(3);
    }

    @Test
    void respostaAs23h30DeBrasiliaContaParaODiaDeBrasiliaNaoParaODiaUtc() {
        // 02:30 UTC do dia 16 = 23:30 do dia 15 em Brasília.
        Instant noite = Instant.parse("2026-12-16T02:30:00Z");
        Instant manha = Instant.parse("2026-12-16T12:00:00Z");
        LocalDate diaDaNoite = linha(noite).getDia();
        LocalDate diaDaManha = linha(manha).getDia();

        assertThat(diaDaNoite).isEqualTo(LocalDate.of(2026, 12, 15));
        LocalDate hoje = LocalDate.now(Clock.fixed(manha, SAO_PAULO));
        var sequencia = SequenciaEstudo.calcular(List.of(diaDaNoite, diaDaManha), hoje);
        assertThat(sequencia.atual()).as("dois dias de Brasília seguidos, mesmo dia em UTC").isEqualTo(2);
    }

    @Test
    void meiaNoiteDeBrasiliaViraODia() {
        Instant antes = Instant.parse("2026-12-16T02:59:59Z");
        Instant depois = Instant.parse("2026-12-16T03:00:00Z");

        assertThat(linha(antes).getDia()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(linha(depois).getDia()).isEqualTo(LocalDate.of(2026, 12, 16));
    }

    private static DesempenhoQuestao linha(Instant respondidoEm) {
        var questao = new QuestaoAplicada(UUID.randomUUID(), UUID.randomUUID(), "Prova", "Geral", null, "Geral", "Q",
                null, 'A', false, Set.of('A', 'B'), null);
        return new DesempenhoQuestao(UUID.randomUUID(), questao, 'A', FonteDesempenho.QUIZ, UUID.randomUUID(),
                respondidoEm, SAO_PAULO);
    }
}
