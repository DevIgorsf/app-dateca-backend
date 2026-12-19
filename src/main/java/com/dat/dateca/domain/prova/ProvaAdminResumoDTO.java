package com.dat.dateca.domain.prova;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ProvaAdminResumoDTO(
        UUID id,
        String titulo,
        String disciplina,
        String dificuldade,
        String status,
        boolean publicada,
        boolean importada,
        int versao,
        UUID versaoAnteriorId,
        UUID proximaVersaoId,
        UUID examId,
        String visibilidade,
        long participantes,
        long emAndamento,
        int totalQuestoes,
        UUID criadorId,
        String criadorNome,
        LocalDate dataAbertura,
        LocalDate dataEncerramento,
        LocalDateTime criadaEm
) {
    public ProvaAdminResumoDTO(Prova prova, long participantes,
        long emAndamento, String criadorNome) {
        this(
                prova.getId(),
                prova.getTitulo(),
                prova.getDisciplina(),
                prova.getDificuldade().getDescription(),
                prova.getStatusCalculado(),
                prova.isPublicada(),
                prova.importadaComOrigem(),
                prova.getVersao(), prova.getVersaoAnteriorId(), prova.getProximaVersaoId(),
                prova.importadaComOrigem() ? prova.getQuestoes().getFirst().getOrigem().getExam().getId() : null,
                prova.getVisibilidade().name(),
                participantes,
                emAndamento,
                prova.getQuestoes().size(),
                prova.getCriadorId(),
                criadorNome,
                prova.getDataAbertura(),
                prova.getDataEncerramento(),
                prova.getCriadaEm()
        );
    }
}
