package com.dat.dateca.avaliacoes.contracts;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Questão de uma prova publicada, com o gabarito vigente. {@code alternativas} traz as letras preenchidas.
 *
 * @param disciplina         disciplina da prova, como foi cadastrada
 * @param origemId           questão importada que deu origem a esta; nulo quando não houver
 * @param topico             tópico da questão importada; na falta dele, a disciplina
 * @param gabaritoVisivelEm  dia em que o aluno poderá ver o gabarito; nulo se já puder
 */
public record QuestaoAplicada(UUID id, UUID provaId, String provaTitulo, String disciplina, UUID origemId,
                              String topico, String enunciado, String comentario, Character gabarito, boolean anulada,
                              Set<Character> alternativas, LocalDate gabaritoVisivelEm) {
    public static final String SEM_TOPICO = "Sem tópico";

    public boolean possuiAlternativa(char letra) {
        return alternativas.contains(Character.toUpperCase(letra));
    }

    public boolean acertou(Character escolhida) {
        return acertou(anulada, gabarito, escolhida);
    }

    /** A anulação concede o ponto inclusive a quem deixou em branco. */
    public static boolean acertou(boolean anulada, Character gabarito, Character escolhida) {
        return anulada || escolhida != null && gabarito != null
                && Character.toUpperCase(gabarito) == Character.toUpperCase(escolhida);
    }
}
