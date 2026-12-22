package com.dat.dateca.instituicoes.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContratoTest {
    private static final LocalDate DIA = LocalDate.of(2027, 3, 1);

    private static Contrato contrato(LocalDate inicio, LocalDate fim) {
        return new Contrato(1, 1, inicio, fim, 2, 30, Set.of(1L), " Proposta ", null, null, null);
    }

    @Test
    void situacaoEPeriodoComOsDoisDiasInclusivos() {
        var c = contrato(DIA, DIA.plusDays(9));
        assertThat(c.situacao(DIA.minusDays(1))).isEqualTo(Contrato.Situacao.AGENDADO);
        assertThat(c.situacao(DIA)).isEqualTo(Contrato.Situacao.VIGENTE);
        assertThat(c.situacao(DIA.plusDays(9))).isEqualTo(Contrato.Situacao.VIGENTE);
        assertThat(c.situacao(DIA.plusDays(10))).isEqualTo(Contrato.Situacao.ENCERRADO);
        assertThat(c.ocupa(DIA.plusDays(9), DIA.plusDays(20))).isTrue();
        assertThat(c.ocupa(DIA.plusDays(10), DIA.plusDays(20))).isFalse();
        var encerrado = c.encerrar(Instant.EPOCH, 7, "Fim");
        assertThat(encerrado.situacao(DIA)).isEqualTo(Contrato.Situacao.ENCERRADO);
        assertThat(encerrado.ocupa(DIA, DIA)).isFalse();
        assertThat(c.observacao()).isEqualTo("Proposta");
        assertThat(c.resumo(Map.of(1L, "Medicina")))
                .isEqualTo("01/03/2027 a 10/03/2027 · 2 vagas de professor · 30 vagas de aluno · Segmentos: Medicina · Proposta");
    }

    @Test
    void recusaPeriodoInvalidoEContratoSemVagas() {
        assertThatThrownBy(() -> contrato(DIA, DIA.minusDays(1))).hasMessageContaining("anterior ao primeiro");
        assertThatThrownBy(() -> contrato(DIA, DIA.plusYears(5).plusDays(1))).hasMessageContaining("5 anos");
        assertThatThrownBy(() -> new Contrato(1, 1, DIA, DIA, 0, 0, Set.of(1L), "", null, null, null)).hasMessageContaining("ao menos uma vaga");
        assertThatThrownBy(() -> new Contrato(1, 1, DIA, DIA, 1, 0, Set.of(), "", null, null, null)).hasMessageContaining("segmento");
    }

    @Test
    void cnpjOpcionalConferidoPelosDigitos() {
        assertThat(Instituicao.nova("  Hospital   Escola ", "11.222.333/0001-81"))
                .satisfies(i -> {
                    assertThat(i.nome()).isEqualTo("Hospital Escola");
                    assertThat(i.documento()).isEqualTo("11222333000181");
                    assertThat(i.resumo()).isEqualTo("Hospital Escola · CNPJ 11.222.333/0001-81 · ativa");
                });
        assertThat(Instituicao.nova("Hospital", " ").documento()).isNull();
        assertThatThrownBy(() -> Instituicao.nova("Hospital", "11222333000182")).hasMessageContaining("CNPJ inválido");
        assertThatThrownBy(() -> Instituicao.nova("Hospital", "00000000000000")).hasMessageContaining("CNPJ inválido");
        assertThatThrownBy(() -> Instituicao.nova(" ", null)).hasMessageContaining("nome");
    }
}
