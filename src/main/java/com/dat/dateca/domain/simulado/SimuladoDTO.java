package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Simulado com as questões. Gabarito e comentário só aparecem depois de finalizado; no treino eles não esperam
 * nenhum encerramento.
 *
 * @param prazo fim do tempo; nulo quando não há limite
 * @param agora relógio do servidor, para o cronômetro não depender do relógio do aluno
 */
public record SimuladoDTO(
        UUID id,
        String disciplina,
        String topico,
        Integer duracaoMinutos,
        Instant iniciadoEm,
        Instant prazo,
        Instant agora,
        long toleranciaSegundos,
        Instant rascunhoSalvoEm,
        boolean finalizado,
        Instant finalizadoEm,
        boolean envioAutomatico,
        Integer acertos,
        int totalQuestoes,
        List<Questao> questoes
) {
    /**
     * @param origem título da prova de onde a questão veio
     */
    public record Questao(
            ProvaQuestaoAlunoDTO questao,
            String origem,
            String topico,
            Character respostaEscolhida,
            Character correctAnswer,
            Boolean correta,
            String comment
    ) {
    }
}
