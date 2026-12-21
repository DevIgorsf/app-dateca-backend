package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.questoes.contracts.PointsEnum;
import com.fasterxml.jackson.annotation.JsonCreator;
import org.springframework.boot.jackson.JacksonMixin;

/** A API recebe a dificuldade pela descrição, como "Médio". O contrato não conhece Jackson. */
@JacksonMixin(PointsEnum.class)
abstract class PointsEnumJson {
    @JsonCreator
    static PointsEnum fromString(String value) {
        throw new UnsupportedOperationException("Apenas declara o criador usado pelo Jackson");
    }
}
