package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.PointsEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * @param duracaoMinutos tempo para responder, contado a partir do início da tentativa; nulo = sem limite
 * @param gabaritoAoFinal modo prova: gabarito, nota e ranking só aparecem depois do encerramento
 */
public record ProvaForm(
        @NotBlank String titulo,
        String descricao,
        @NotBlank String disciplina,
        @NotNull PointsEnum dificuldade,
        String capaUrl,
        @Valid List<ProvaQuestaoForm> questoes,
        LocalDate dataAbertura,
        LocalTime horaAbertura,
        LocalDate dataEncerramento,
        Integer maxParticipantes,
        @NotNull VisibilidadeProva visibilidade,
        String status,
        @Min(1) @Max(Prova.DURACAO_MAXIMA_MINUTOS) Integer duracaoMinutos,
        Boolean gabaritoAoFinal
) {
    /** Prova sem limite de tempo e com gabarito imediato. */
    public ProvaForm(String titulo, String descricao, String disciplina, PointsEnum dificuldade, String capaUrl,
                     List<ProvaQuestaoForm> questoes, LocalDate dataAbertura, LocalTime horaAbertura,
                     LocalDate dataEncerramento, Integer maxParticipantes, VisibilidadeProva visibilidade,
                     String status) {
        this(titulo, descricao, disciplina, dificuldade, capaUrl, questoes, dataAbertura, horaAbertura,
                dataEncerramento, maxParticipantes, visibilidade, status, null, null);
    }
}
