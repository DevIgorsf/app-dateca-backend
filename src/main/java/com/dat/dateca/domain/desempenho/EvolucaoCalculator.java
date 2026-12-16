package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.desempenho.EvolucaoDTO.PontoFraco;
import com.dat.dateca.domain.desempenho.EvolucaoDTO.Semana;
import com.dat.dateca.domain.desempenho.EvolucaoDTO.Tendencia;
import com.dat.dateca.domain.desempenho.EvolucaoDTO.Topico;
import com.dat.dateca.domain.desempenho.EvolucaoDTO.Totais;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Monta a evolução a partir das contagens por tópico e dia. Sem acesso a banco, para ser testável. */
final class EvolucaoCalculator {

    /** Semanas comparadas em cada janela da tendência (recente contra a anterior). */
    static final int JANELA_TENDENCIA = 4;
    /** Respostas mínimas em cada janela para a tendência valer. */
    static final int MINIMO_POR_JANELA = 5;
    /** Variações menores que 5 pontos percentuais contam como estáveis. */
    static final double LIMIAR_ESTAVEL = 0.05;
    static final int MINIMO_PONTO_FRACO = 5;
    static final double TAXA_PONTO_FRACO = 0.7;
    static final int LIMITE_PONTOS_FRACOS = 5;

    private EvolucaoCalculator() {
    }

    static LocalDate inicioDaSemana(LocalDate dia) {
        return dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /**
     * @param semanaInicial segunda-feira da primeira semana
     * @param semanas       quantas semanas a série cobre; contagens fora delas são ignoradas
     */
    static EvolucaoDTO calcular(List<ContagemTopicoDia> contagens, Map<String, Long> alunosPorTopico,
                                LocalDate semanaInicial, int semanas) {
        Map<String, long[][]> porTopico = new LinkedHashMap<>();
        long respondidas = 0;
        long acertosTotais = 0;

        for (ContagemTopicoDia contagem : contagens) {
            long indice = ChronoUnit.WEEKS.between(semanaInicial, inicioDaSemana(contagem.dia()));
            if (indice < 0 || indice >= semanas) {
                continue;
            }
            long[][] serie = porTopico.computeIfAbsent(contagem.topico(), t -> new long[semanas][2]);
            serie[(int) indice][0] += contagem.total();
            serie[(int) indice][1] += contagem.acertos();
            respondidas += contagem.total();
            acertosTotais += contagem.acertos();
        }

        List<Topico> topicos = new ArrayList<>();
        for (Map.Entry<String, long[][]> entrada : porTopico.entrySet()) {
            topicos.add(topico(entrada.getKey(), entrada.getValue(), semanaInicial,
                    alunosPorTopico.getOrDefault(entrada.getKey(), 0L)));
        }
        topicos.sort(Comparator.comparingLong(Topico::total).reversed().thenComparing(Topico::topico));

        List<PontoFraco> pontosFracos = topicos.stream()
                .filter(t -> t.total() >= MINIMO_PONTO_FRACO && t.taxa() < TAXA_PONTO_FRACO)
                .sorted(Comparator.comparingDouble(Topico::taxa)
                        .thenComparing(Comparator.comparingLong(Topico::total).reversed()))
                .limit(LIMITE_PONTOS_FRACOS)
                .map(t -> new PontoFraco(t.topico(), t.total(), t.taxa(), t.tendencia()))
                .toList();

        return new EvolucaoDTO(semanaInicial, semanaInicial.plusWeeks(semanas - 1L),
                new Totais(respondidas, acertosTotais, taxa(acertosTotais, respondidas)), topicos, pontosFracos);
    }

    private static Topico topico(String nome, long[][] serie, LocalDate semanaInicial, long alunos) {
        List<Semana> semanas = new ArrayList<>(serie.length);
        long total = 0;
        long acertos = 0;
        for (int i = 0; i < serie.length; i++) {
            semanas.add(new Semana(semanaInicial.plusWeeks(i), serie[i][0], serie[i][1], taxa(serie[i][1], serie[i][0])));
            total += serie[i][0];
            acertos += serie[i][1];
        }

        Tendencia tendencia = Tendencia.INSUFICIENTE;
        Double variacao = null;
        int janela = Math.min(JANELA_TENDENCIA, serie.length / 2);
        if (janela > 0) {
            long[] recente = somar(serie, serie.length - janela, serie.length);
            long[] anterior = somar(serie, serie.length - 2 * janela, serie.length - janela);
            if (recente[0] >= MINIMO_POR_JANELA && anterior[0] >= MINIMO_POR_JANELA) {
                double delta = (double) recente[1] / recente[0] - (double) anterior[1] / anterior[0];
                variacao = arredondar(delta);
                tendencia = Math.abs(delta) < LIMIAR_ESTAVEL ? Tendencia.ESTAVEL
                        : delta > 0 ? Tendencia.SUBINDO : Tendencia.CAINDO;
            }
        }

        return new Topico(nome, total, acertos, taxa(acertos, total), alunos, tendencia, variacao, semanas);
    }

    private static long[] somar(long[][] serie, int de, int ate) {
        long[] soma = new long[2];
        for (int i = de; i < ate; i++) {
            soma[0] += serie[i][0];
            soma[1] += serie[i][1];
        }
        return soma;
    }

    private static Double taxa(long acertos, long total) {
        return total == 0 ? null : arredondar((double) acertos / total);
    }

    private static double arredondar(double valor) {
        return Math.round(valor * 10_000) / 10_000.0;
    }
}
