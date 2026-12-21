package com.dat.dateca.questoes.contracts;

import java.util.List;

/** Conteúdo atual de uma questão, com as correções publicadas, para ser copiado em outro material. */
public record QuestaoReutilizavel(String enunciado, String textoBase, Character gabarito,
                                  List<Alternativa> alternativas, List<ImagemDeQuestao> imagens, String topico) {

    public record Alternativa(char letra, String texto) {
    }

    public QuestaoReutilizavel comTopico(String novo) {
        return new QuestaoReutilizavel(enunciado, textoBase, gabarito, alternativas, imagens, novo);
    }
}
