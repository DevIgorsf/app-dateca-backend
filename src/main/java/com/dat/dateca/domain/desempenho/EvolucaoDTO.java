package com.dat.dateca.domain.desempenho;

import java.time.LocalDate;
import java.util.List;

/**
 * Taxa de acerto por tópico, semana a semana. Taxas vão de 0 a 1 e são {@code null} quando não há respostas.
 * As semanas começam na segunda-feira, no fuso America/Sao_Paulo.
 */
public record EvolucaoDTO(
        LocalDate semanaInicial,
        LocalDate semanaFinal,
        Totais totais,
        List<Topico> topicos,
        List<PontoFraco> pontosFracos
) {

    public record Totais(long respondidas, long acertos, Double taxa) {
    }

    public record Topico(
            String topico,
            long total,
            long acertos,
            Double taxa,
            /** Alunos distintos que responderam o tópico; sempre 1 na visão do aluno. */
            long alunos,
            Tendencia tendencia,
            /** Diferença de taxa entre a janela recente e a anterior, de -1 a 1; nula se insuficiente. */
            Double variacao,
            List<Semana> semanas
    ) {
    }

    public record Semana(LocalDate inicio, long total, long acertos, Double taxa) {
    }

    public record PontoFraco(String topico, long total, Double taxa, Tendencia tendencia) {
    }

    public enum Tendencia {
        SUBINDO,
        ESTAVEL,
        CAINDO,
        /** Poucas respostas numa das janelas para comparar. */
        INSUFICIENTE
    }
}
