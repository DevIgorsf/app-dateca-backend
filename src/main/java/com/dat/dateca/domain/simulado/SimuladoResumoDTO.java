package com.dat.dateca.domain.simulado;

import java.util.List;
import java.time.Instant;
import java.util.UUID;

public record SimuladoResumoDTO(
        UUID id,
        List<String> filtros,
        Integer duracaoMinutos,
        int questoes,
        Instant iniciadoEm,
        boolean finalizado,
        Instant finalizadoEm,
        Integer acertos,
        Integer totalQuestoes
) {
    public SimuladoResumoDTO(Simulado simulado) {
        this(simulado.getId(), simulado.filtros(), simulado.getDuracaoMinutos(),
                simulado.getQuestoes().size(), simulado.getCriadoEm(), simulado.isFinalizado(),
                simulado.getFinalizadoEm(), simulado.getAcertos(), simulado.getTotalQuestoes());
    }
}
