package com.dat.dateca.questoes.application;

import com.dat.dateca.domain.question.QuestionMultipleChoiceRandDTO;
import com.dat.dateca.domain.question.QuestionService;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.QuizCompartilhado;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/** Implementa o quiz compartilhado sobre o serviço do quiz. */
@Service
@RequiredArgsConstructor
class QuizParaModulos implements QuizCompartilhado {
    private final QuestionService quiz;

    @Override
    public Optional<Questao> questao(UUID id, UUID aluno) {
        return quiz.doQuiz(id, aluno).map(QuizParaModulos::questao);
    }

    @Override
    public Optional<Character> gabarito(UUID id, UUID aluno) {
        return quiz.correcao(id, aluno, 'A').map(c -> c.answerCorrect());
    }

    @Override
    public Correcao responder(UUID id, String alternativa, ContaAutenticada conta) {
        var resultado = quiz.answerQuestion(id.toString(), alternativa, conta);
        return new Correcao(resultado.answer(), Boolean.TRUE.equals(resultado.result()));
    }

    private static Questao questao(QuestionMultipleChoiceRandDTO q) {
        return new Questao(UUID.fromString(q.id().toString()), q.statement(), q.alternativeA(), q.alternativeB(),
                q.alternativeC(), q.alternativeD(), q.alternativeE(),
                q.images().stream().map(i -> new Imagem(i.imagem(), i.contentType(), i.alternativeLabel())).toList(),
                q.provaTitulo(), q.numeroQuestao());
    }
}
