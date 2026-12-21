package com.dat.dateca.questoes.contracts;

import java.util.List;
import java.util.UUID;

/** Questão de prova aberta ao quiz. {@code alternativas} tem as cinco posições de A a E, nulas quando ausentes. */
public record QuestaoDeProva(UUID id, String enunciado, List<String> alternativas, Character gabarito,
                             PointsEnum dificuldade, String provaTitulo, int numero) {
    public String alternativa(char letra) {
        int posicao = Character.toUpperCase(letra) - 'A';
        return posicao < 0 || posicao >= alternativas.size() ? null : alternativas.get(posicao);
    }

    public boolean possuiAlternativa(char letra) {
        String texto = alternativa(letra);
        return texto != null && !texto.isBlank();
    }
}
