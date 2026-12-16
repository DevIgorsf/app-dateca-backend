package com.dat.dateca.domain.gamificacao;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ConquistaTest {

    private static final SequenciaEstudo SEM_SEQUENCIA = new SequenciaEstudo(0, 0, false, null);

    @Test
    void alunoNovoNaoTemNenhuma() {
        assertThat(alcancadas(new EstatisticasAluno(0, SEM_SEQUENCIA, 0, 0, 0, false, 0, false))).isEmpty();
    }

    @Test
    void cadaRegraUsaSeuLimite() {
        var estatisticas = new EstatisticasAluno(100, new SequenciaEstudo(0, 7, false, null), 1, 0, 1, true, 9, true);

        assertThat(alcancadas(estatisticas)).containsExactlyInAnyOrder(
                Conquista.PRIMEIRA_QUESTAO, Conquista.CEM_QUESTOES, Conquista.SEQUENCIA_3, Conquista.SEQUENCIA_7,
                Conquista.PRIMEIRA_PROVA, Conquista.PROVA_GABARITADA, Conquista.PRIMEIRA_REVISAO,
                Conquista.META_SEMANAL);
    }

    @Test
    void sequenciaUsaAMelhorParaNaoPerderConquistaQuandoQuebra() {
        var quebrada = new EstatisticasAluno(30, new SequenciaEstudo(0, 30, false, null), 0, 0, 0, false, 0, false);

        assertThat(alcancadas(quebrada)).contains(Conquista.SEQUENCIA_30);
    }

    private static Set<Conquista> alcancadas(EstatisticasAluno estatisticas) {
        return Arrays.stream(Conquista.values()).filter(c -> c.alcancada(estatisticas)).collect(Collectors.toSet());
    }
}
