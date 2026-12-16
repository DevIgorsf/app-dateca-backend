package com.dat.dateca.domain.caderno;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LeitnerTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 16);

    @Test
    void erroVaiParaCaixaUmComRevisaoAmanha() {
        assertThat(Leitner.aoErrar(HOJE)).isEqualTo(new Leitner.Agenda(1, 0, HOJE.plusDays(1)));
    }

    @Test
    void acertosSobemDeCaixaComIntervalos1_3_7_15ESaemNoQuartoSeguido() {
        Leitner.Agenda agenda = Leitner.aoErrar(HOJE);
        LocalDate dia = agenda.proximaRevisao();

        agenda = Leitner.aoAcertar(agenda.caixa(), agenda.acertosSeguidos(), dia);
        assertThat(agenda).isEqualTo(new Leitner.Agenda(2, 1, dia.plusDays(3)));

        dia = agenda.proximaRevisao();
        agenda = Leitner.aoAcertar(agenda.caixa(), agenda.acertosSeguidos(), dia);
        assertThat(agenda).isEqualTo(new Leitner.Agenda(3, 2, dia.plusDays(7)));

        dia = agenda.proximaRevisao();
        agenda = Leitner.aoAcertar(agenda.caixa(), agenda.acertosSeguidos(), dia);
        assertThat(agenda).isEqualTo(new Leitner.Agenda(4, 3, dia.plusDays(15)));

        agenda = Leitner.aoAcertar(agenda.caixa(), agenda.acertosSeguidos(), agenda.proximaRevisao());
        assertThat(agenda.concluida()).isTrue();
        assertThat(agenda.acertosSeguidos()).isEqualTo(4);
    }

    @Test
    void intervaloContaDoDiaDaRevisaoMesmoQuandoElaAtrasou() {
        LocalDate atrasada = HOJE.plusDays(10);

        assertThat(Leitner.aoAcertar(1, 0, atrasada).proximaRevisao()).isEqualTo(atrasada.plusDays(3));
    }

    @Test
    void viradaDeAnoEMesUsamDiasDeCalendario() {
        assertThat(Leitner.aoAcertar(3, 2, LocalDate.of(2026, 12, 25)).proximaRevisao())
                .isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(Leitner.aoErrar(LocalDate.of(2028, 2, 28)).proximaRevisao()).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void erroNoMeioZeraASequencia() {
        CadernoItem item = novoItem(HOJE, null);
        item.revisar(true, HOJE.plusDays(1), Instant.now());
        item.revisar(true, HOJE.plusDays(4), Instant.now());
        assertThat(item.getCaixa()).isEqualTo(3);

        item.revisar(false, HOJE.plusDays(11), Instant.now());

        assertThat(item.getCaixa()).isEqualTo(1);
        assertThat(item.getAcertosSeguidos()).isZero();
        assertThat(item.getProximaRevisao()).isEqualTo(HOJE.plusDays(12));
        assertThat(item.getErros()).isEqualTo(2);
    }

    @Test
    void quatroAcertosSeguidosTiramDoCadernoENovoErroTrazDeVolta() {
        CadernoItem item = novoItem(HOJE, null);
        LocalDate dia = item.getProximaRevisao();
        for (int i = 0; i < 4; i++) {
            item.revisar(true, dia, Instant.now());
            dia = item.getProximaRevisao() != null ? item.getProximaRevisao() : dia;
        }
        assertThat(item.getConcluidoEm()).isNotNull();
        assertThat(item.paraRevisar(dia.plusYears(1))).isFalse();

        item.registrarErro(item.getProvaQuestaoId(), dia, null);

        assertThat(item.getConcluidoEm()).isNull();
        assertThat(item.getCaixa()).isEqualTo(1);
        assertThat(item.paraRevisar(dia.plusDays(1))).isTrue();
    }

    @Test
    void erroEmModoProvaSoVenceQuandoOGabaritoSai() {
        LocalDate liberacao = HOJE.plusDays(5);
        CadernoItem item = novoItem(HOJE, liberacao);

        assertThat(item.getProximaRevisao()).isEqualTo(liberacao);
        assertThat(item.visivel(liberacao.minusDays(1))).isFalse();
        assertThat(item.paraRevisar(liberacao)).isTrue();
    }

    private static CadernoItem novoItem(LocalDate dia, LocalDate visivelAPartir) {
        return new CadernoItem(UUID.randomUUID(), UUID.randomUUID(), null, "Álgebra", "Matemática", dia,
                visivelAPartir, Instant.now());
    }
}
