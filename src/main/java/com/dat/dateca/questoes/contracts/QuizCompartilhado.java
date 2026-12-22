package com.dat.dateca.questoes.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * O quiz para outros módulos, como o duelo ao vivo. Os campos da questão seguem os nomes do quiz, para o aplicativo
 * mostrar as duas do mesmo jeito.
 */
public interface QuizCompartilhado {
    record Imagem(byte[] imagem, String contentType, Character alternativeLabel) {
    }

    record Questao(UUID id, String statement, String alternativeA, String alternativeB, String alternativeC,
                   String alternativeD, String alternativeE, List<Imagem> images, String provaTitulo,
                   Integer numeroQuestao) {
    }

    record Correcao(char alternativa, boolean acertou) {
    }

    /** Sem o gabarito. Vazio se a questão não estiver aberta ao quiz para o aluno. */
    Optional<Questao> questao(UUID id, UUID aluno);

    Optional<Character> gabarito(UUID id, UUID aluno);

    /** Responde pelo quiz: pontua, entra no desempenho, no caderno e na sequência. */
    Correcao responder(UUID id, String alternativa, ContaAutenticada conta);
}
