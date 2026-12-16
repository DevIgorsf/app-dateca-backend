package com.dat.dateca.domain.prova;

import com.dat.dateca.domain.question.PointsEnum;

import java.util.UUID;

public record ProvaQuestaoResumoDTO(UUID id, UUID provaId, String tituloProva, int ordem,
                                    String statement, PointsEnum dificuldade) {
}
