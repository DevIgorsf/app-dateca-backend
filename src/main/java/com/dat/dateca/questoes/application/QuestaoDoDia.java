package com.dat.dateca.questoes.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.domain.question.QuestionAnswerDTO;
import com.dat.dateca.domain.question.QuestionMultipleChoiceRandDTO;
import com.dat.dateca.domain.question.QuestionService;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.application.RespostasDoDia.Resposta;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Uma questão do quiz por dia, a mesma para quem vê o mesmo banco. Cada aluno tem uma tentativa por dia de Brasília.
 * A resposta segue pelo quiz: pontua, entra no desempenho e na sequência.
 */
@Service
@RequiredArgsConstructor
public class QuestaoDoDia {
    private static final String JA_RESPONDIDA = "Você já respondeu a questão de hoje. Amanhã tem outra.";

    /** @param resposta nula enquanto o aluno não respondeu hoje; {@code questao} pode faltar se ela saiu do quiz */
    public record Dia(LocalDate dia, QuestionMultipleChoiceRandDTO questao, QuestionAnswerDTO resposta) {
    }

    private final QuestoesDeProva questoesDeProva;
    private final QuestionService quiz;
    private final AlunosDaConta alunos;
    private final RespostasDoDia respostas;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Dia hoje(ContaAutenticada conta) {
        UUID aluno = aluno(conta);
        LocalDate dia = LocalDate.now(clock);
        var resposta = respostas.doDia(aluno, dia).orElse(null);
        if (resposta != null) {
            var questao = quiz.doQuiz(resposta.questao(), aluno).orElse(null);
            var correcao = quiz.correcao(resposta.questao(), aluno, resposta.alternativa())
                    .orElse(new QuestionAnswerDTO(null, resposta.alternativa(), resposta.acertou(), null));
            return new Dia(dia, questao, correcao);
        }
        UUID escolhida = escolher(aluno, dia);
        return new Dia(dia, quiz.doQuiz(escolhida, aluno)
                .orElseThrow(() -> new NaoEncontradoException("Nenhuma questão disponível hoje")), null);
    }

    /** Uma segunda resposta no mesmo dia, mesmo simultânea, é recusada e desfaz a do quiz junto com a transação. */
    @Transactional
    public Dia responder(ContaAutenticada conta, String alternativa) {
        UUID aluno = aluno(conta);
        LocalDate dia = LocalDate.now(clock);
        if (respostas.doDia(aluno, dia).isPresent()) throw new ConflitoException(JA_RESPONDIDA);
        UUID escolhida = escolher(aluno, dia);
        QuestionAnswerDTO resultado = quiz.answerQuestion(escolhida.toString(), alternativa, conta);
        var resposta = new Resposta(escolhida, resultado.answer(), resultado.result());
        if (!respostas.registrar(aluno, dia, resposta, LocalDateTime.now(clock))) {
            throw new ConflitoException(JA_RESPONDIDA);
        }
        return new Dia(dia, quiz.doQuiz(escolhida, aluno).orElse(null), resultado);
    }

    /**
     * A questão do dia é a de menor resumo de "dia + id" entre as abertas ao quiz. Fica igual o dia todo e não depende
     * da ordem da lista, que pode mudar quando uma prova entra ou sai de aplicação.
     */
    private UUID escolher(UUID aluno, LocalDate dia) {
        List<UUID> abertas = questoesDeProva.abertasAoQuiz(aluno, LocalDateTime.now(clock));
        return abertas.stream()
                .min(Comparator.comparing((UUID id) -> UUID.nameUUIDFromBytes(
                        (dia + ":" + id).getBytes(StandardCharsets.UTF_8))).thenComparing(id -> id))
                .orElseThrow(() -> new NaoEncontradoException("Nenhuma questão disponível hoje"));
    }

    private UUID aluno(ContaAutenticada conta) {
        UUID aluno = alunos.idDoAluno(conta);
        if (aluno == null) throw new AcessoNegadoException("A questão do dia é para alunos");
        return aluno;
    }
}
