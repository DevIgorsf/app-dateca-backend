package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.desempenho.EvolucaoDTO.Tendencia;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EvolucaoCalculatorTest {

    /** Segunda-feira. */
    private static final LocalDate INICIO = LocalDate.of(2026, 9, 28);

    @Test
    void semanaComecaNaSegundaFeira() {
        assertThat(EvolucaoCalculator.inicioDaSemana(LocalDate.of(2026, 12, 20))).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(EvolucaoCalculator.inicioDaSemana(LocalDate.of(2026, 12, 14))).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void agrupaDiasNaSemanaEPreencheSemanasSemRespostas() {
        var contagens = List.of(
                new ContagemTopicoDia("Álgebra", INICIO, 3L, 1L),
                new ContagemTopicoDia("Álgebra", INICIO.plusDays(6), 1L, 1L),
                new ContagemTopicoDia("Álgebra", INICIO.plusWeeks(2), 4L, 3L),
                new ContagemTopicoDia("Álgebra", INICIO.minusDays(1), 9L, 9L));

        EvolucaoDTO evolucao = EvolucaoCalculator.calcular(contagens, Map.of("Álgebra", 1L), INICIO, 3);

        var topico = evolucao.topicos().getFirst();
        assertThat(topico.semanas()).extracting(EvolucaoDTO.Semana::total).containsExactly(4L, 0L, 4L);
        assertThat(topico.semanas()).extracting(EvolucaoDTO.Semana::taxa).containsExactly(0.5, null, 0.75);
        assertThat(topico.total()).isEqualTo(8);
        assertThat(topico.taxa()).isEqualTo(0.625);
        assertThat(evolucao.totais().respondidas()).isEqualTo(8);
        assertThat(evolucao.semanaFinal()).isEqualTo(INICIO.plusWeeks(2));
    }

    @Test
    void tendenciaComparaAsUltimasQuatroSemanasComAsQuatroAnteriores() {
        var subindo = serie("Física", 8, semana -> semana < 4 ? 2 : 4);
        var caindo = serie("Química", 8, semana -> semana < 4 ? 4 : 1);
        var estavel = serie("Biologia", 8, semana -> 3);
        var contagens = new ArrayList<ContagemTopicoDia>();
        contagens.addAll(subindo);
        contagens.addAll(caindo);
        contagens.addAll(estavel);

        var topicos = EvolucaoCalculator.calcular(contagens, Map.of(), INICIO, 8).topicos();

        assertThat(topico(topicos, "Física").tendencia()).isEqualTo(Tendencia.SUBINDO);
        assertThat(topico(topicos, "Física").variacao()).isEqualTo(0.5);
        assertThat(topico(topicos, "Química").tendencia()).isEqualTo(Tendencia.CAINDO);
        assertThat(topico(topicos, "Biologia").tendencia()).isEqualTo(Tendencia.ESTAVEL);
    }

    @Test
    void tendenciaInsuficienteComPoucasRespostasNumaJanela() {
        var contagens = List.of(
                new ContagemTopicoDia("Física", INICIO, 20L, 5L),
                new ContagemTopicoDia("Física", INICIO.plusWeeks(7), 4L, 4L));

        var topico = EvolucaoCalculator.calcular(contagens, Map.of(), INICIO, 8).topicos().getFirst();

        assertThat(topico.tendencia()).isEqualTo(Tendencia.INSUFICIENTE);
        assertThat(topico.variacao()).isNull();
    }

    @Test
    void pontosFracosExigemCincoRespostasETaxaAbaixoDeSetentaPorCento() {
        var contagens = List.of(
                new ContagemTopicoDia("Fraco", INICIO, 10L, 2L),
                new ContagemTopicoDia("Mediano", INICIO, 10L, 6L),
                new ContagemTopicoDia("Forte", INICIO, 10L, 9L),
                new ContagemTopicoDia("Pouco", INICIO, 4L, 0L));

        var fracos = EvolucaoCalculator.calcular(contagens, Map.of(), INICIO, 1).pontosFracos();

        assertThat(fracos).extracting(EvolucaoDTO.PontoFraco::topico).containsExactly("Fraco", "Mediano");
    }

    @Test
    void semRespostasDevolveSerieVazia() {
        EvolucaoDTO evolucao = EvolucaoCalculator.calcular(List.of(), Map.of(), INICIO, 12);

        assertThat(evolucao.topicos()).isEmpty();
        assertThat(evolucao.pontosFracos()).isEmpty();
        assertThat(evolucao.totais().taxa()).isNull();
    }

    private static List<ContagemTopicoDia> serie(String topico, int semanas,
                                                 java.util.function.IntUnaryOperator acertosNaSemana) {
        List<ContagemTopicoDia> contagens = new ArrayList<>();
        for (int i = 0; i < semanas; i++) {
            contagens.add(new ContagemTopicoDia(topico, INICIO.plusWeeks(i), 4L, (long) acertosNaSemana.applyAsInt(i)));
        }
        return contagens;
    }

    private static EvolucaoDTO.Topico topico(List<EvolucaoDTO.Topico> topicos, String nome) {
        return topicos.stream().filter(t -> t.topico().equals(nome)).findFirst().orElseThrow();
    }
}
