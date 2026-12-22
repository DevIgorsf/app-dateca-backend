package com.dat.dateca.domain.prova;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/** @param sorteada desafio rápido: questões sorteadas do banco, que o autor também responde */
public record ProvaResumoDTO(
        UUID id,
        String titulo,
        String disciplina,
        String dificuldade,
        String capaUrl,
        String status,
        long participantes,
        boolean rankingDisponivel,
        LocalDate dataAbertura,
        LocalTime horaAbertura,
        LocalDate dataEncerramento,
        Integer maxParticipantes,
        String visibilidade,
        LocalDateTime criadaEm,
        Integer duracaoMinutos,
        boolean gabaritoAoFinal,
        boolean historica,
        boolean desafio,
        String retiradaMotivo,
        boolean sorteada
) {
    public ProvaResumoDTO(Prova prova, long participantes) {
        this(
                prova.getId(),
                prova.tituloComVersao(),
                prova.getDisciplina(),
                prova.getDificuldade().getDescription(),
                prova.getCapaUrl(),
                prova.getStatusCalculado(),
                participantes,
                prova.isRankingDisponivel(),
                prova.getDataAbertura(),
                prova.getHoraAbertura(),
                prova.getDataEncerramento(),
                prova.getMaxParticipantes(),
                prova.getVisibilidade().name(),
                prova.getCriadaEm(),
                prova.getDuracaoMinutos(),
                prova.isGabaritoAoFinal(),
                prova.getProximaVersaoId() != null,
                prova.isDesafio(),
                prova.getRetiradaMotivo(),
                prova.isSorteada()
        );
    }
}
