package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** AR4. A tentativa protege as próprias transições, sem depender do caso de uso. */
class ProvaTentativaTest {
    private static final Instant INICIO = Instant.parse("2026-12-20T12:00:00Z");
    private static final Instant LIMITE = INICIO.plus(Duration.ofMinutes(30));
    private static final Instant ULTIMO_INSTANTE = LIMITE.plus(PrazoResposta.TOLERANCIA);
    private static final Instant DEPOIS = ULTIMO_INSTANTE.plusNanos(1);

    private static ProvaTentativa tentativa(Integer duracao) {
        var form = new ProvaForm("Prova", null, "Geral", PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q", "a", "b", null, null, null, 'A', null)), null, null, null, null,
                VisibilidadeProva.TODOS, null, duracao, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        ReflectionTestUtils.setField(prova, "id", UUID.randomUUID());
        return new ProvaTentativa(prova, UUID.randomUUID(), INICIO);
    }

    @Test
    void rascunhoAceitoAteOFimDaToleranciaERecusadoNoInstanteSeguinte() {
        var tentativa = tentativa(30);
        assertThat(tentativa.getPrazo()).isEqualTo(LIMITE);
        tentativa.salvarRascunho(Map.of(UUID.randomUUID(), 'A'), ULTIMO_INSTANTE);
        assertThat(tentativa.getRascunhoSalvoEm()).isEqualTo(ULTIMO_INSTANTE);
        assertThatThrownBy(() -> tentativa.salvarRascunho(Map.of(), DEPOIS))
                .isInstanceOf(ProvaConflitoException.class).hasMessageContaining("tempo");
        assertThat(tentativa.rascunhoPorQuestao()).hasSize(1);
    }

    @Test
    void envioDoAlunoValeAteOFimDaToleranciaEOAutomaticoSoDepois() {
        assertThatThrownBy(() -> tentativa(30).finalizar(DEPOIS, false)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tentativa(30).finalizar(ULTIMO_INSTANTE, true)).isInstanceOf(IllegalStateException.class);

        var doAluno = tentativa(30);
        doAluno.finalizar(ULTIMO_INSTANTE, false);
        assertThat(doAluno.isEnvioAutomatico()).isFalse();

        var automatica = tentativa(30);
        automatica.finalizar(DEPOIS, true);
        assertThat(automatica.isEnvioAutomatico()).isTrue();
        assertThat(automatica.getFinalizadaEm()).isEqualTo(DEPOIS);
    }

    @Test
    void finalizaUmaVezENaoAceitaRascunhoDepois() {
        var tentativa = tentativa(30);
        tentativa.finalizar(LIMITE, false);
        assertThatThrownBy(() -> tentativa.finalizar(LIMITE, false))
                .isInstanceOf(ProvaConflitoException.class).hasMessageContaining("já respondeu");
        assertThatThrownBy(() -> tentativa.salvarRascunho(Map.of(), LIMITE)).isInstanceOf(ProvaConflitoException.class);
        assertThat(tentativa.getFinalizadaEm()).isEqualTo(LIMITE);
    }

    @Test
    void semDuracaoNuncaVenceNemEnviaAutomaticamente() {
        var tentativa = tentativa(null);
        Instant muitoDepois = INICIO.plus(Duration.ofDays(365));
        assertThat(tentativa.getPrazo()).isNull();
        tentativa.salvarRascunho(Map.of(), muitoDepois);
        assertThatThrownBy(() -> tentativa.finalizar(muitoDepois, true)).isInstanceOf(IllegalStateException.class);
        tentativa.finalizar(muitoDepois, false);
        assertThat(tentativa.isFinalizada()).isTrue();
    }
}
