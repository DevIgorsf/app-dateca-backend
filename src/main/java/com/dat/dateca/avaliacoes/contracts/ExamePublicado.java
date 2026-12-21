package com.dat.dateca.avaliacoes.contracts;

import java.util.List;
import java.util.UUID;

/** Conteúdo publicado, para comparação com o rascunho que o originou. */
public record ExamePublicado(String title, String institution, Integer year, String edition, String subjectArea,
                             List<Questao> questions) {

    public record Questao(UUID id, UUID draftQuestionId, Integer number, String statement,
                          Character correctAlternativeLabel, Integer sourcePageNumber,
                          List<Alternativa> alternatives, List<Imagem> images, String topic, TextoBase sharedText) {
    }

    public record Alternativa(UUID id, Character label, String text) {
    }

    public record Imagem(UUID id, String storageKey, String contentType, Character alternativeLabel) {
    }
}
