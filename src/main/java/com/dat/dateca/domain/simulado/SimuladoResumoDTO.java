package com.dat.dateca.domain.simulado;

import java.time.Instant;
import java.util.UUID;

public record SimuladoResumoDTO(
        UUID id,
        String disciplina,
        String topico,
        Integer duracaoMinutos,
        int questoes,
        Instant iniciadoEm,
        boolean finalizado,
        Instant finalizadoEm,
        Integer acertos,
        Integer totalQuestoes
) {
    public SimuladoResumoDTO(Simulado simulado) {
        this(simulado.getId(), simulado.getDisciplina(), simulado.getTopico(), simulado.getDuracaoMinutos(),
                simulado.getQuestoes().size(), simulado.getCriadoEm(), simulado.isFinalizado(),
                simulado.getFinalizadoEm(), simulado.getAcertos(), simulado.getTotalQuestoes());
    }
}
