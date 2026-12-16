package com.dat.dateca.domain.prova;

import java.util.List;
import java.util.UUID;

/**
 * Relatório de desempenho de uma prova. Estatísticas sem amostra suficiente
 * vêm nulas, para o painel não exibir 0% onde ninguém respondeu.
 */
public record ProvaRelatorioDTO(
        UUID provaId,
        int totalQuestoes,
        int participantes,
        Double mediaAcertos,
        Double medianaAcertos,
        Integer maiorAcerto,
        Integer menorAcerto,
        Double taxaAcertoGeral,
        List<Faixa> distribuicaoAcertos,
        List<Questao> questoes,
        int submissoesDesatualizadas
) {
    /** Quantos alunos acertaram exatamente {@code acertos} questões. */
    public record Faixa(int acertos, int alunos) {
    }

    public record Questao(
            UUID questaoId,
            int numero,
            String enunciado,
            Character gabarito,
            int acertos,
            int erros,
            int emBranco,
            Double taxaAcerto,
            /** Índice de discriminação (grupos superior e inferior de 27%), de -1 a 1. */
            Double indiceDiscriminacao,
            /** Alternativa errada mais marcada; aponta o erro conceitual mais comum. */
            Character distratorMaisMarcado,
            List<Alternativa> alternativas
    ) {
    }

    public record Alternativa(char letra, int marcacoes, boolean correta) {
    }
}
