package com.dat.dateca.acesso.domain;

import com.dat.dateca.acesso.domain.Direitos.Concedido;
import com.dat.dateca.acesso.domain.Direitos.TipoOrigem;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DireitosTest {
    private static final Instant AGORA = Instant.parse("2027-02-28T15:00:00Z");

    private static Plano plano(long id, boolean gratuito, Map<Recurso, Beneficio> beneficios, Set<Long> segmentos) {
        return new Plano(id, Publico.ALUNO, "P" + id, "", gratuito, true, false, false, 0, beneficios, segmentos);
    }

    private static Concedido concedido(Plano plano, Concessao.Tipo tipo, Instant fim) {
        return new Concedido(new Concessao(plano.id() * 10, 7, plano.id(), tipo, "m", AGORA.minusSeconds(60), fim,
                1L, null, null, null), plano);
    }

    @Test
    void valeOMelhorBeneficioENoEmpateOGratuitoExplica() {
        var gratuito = plano(1, true, Map.of(Recurso.SIMULADO, new Beneficio(Recurso.SIMULADO, Modo.LIMITADO, 5),
                Recurso.QUIZ, Beneficio.livre(Recurso.QUIZ)), Set.of(1L));
        var piloto = plano(2, false, Map.of(Recurso.SIMULADO, new Beneficio(Recurso.SIMULADO, Modo.LIMITADO, 20),
                Recurso.QUIZ, Beneficio.livre(Recurso.QUIZ)), Set.of(1L, 2L));
        var direitos = Direitos.de(gratuito, List.of(concedido(piloto, Concessao.Tipo.MANUAL, AGORA.plusSeconds(60))), AGORA);

        assertThat(direitos.recurso(Recurso.SIMULADO).beneficio().limite()).isEqualTo(20);
        assertThat(direitos.recurso(Recurso.SIMULADO).origem().tipo()).isEqualTo(TipoOrigem.MANUAL);
        assertThat(direitos.recurso(Recurso.QUIZ).origem().tipo()).isEqualTo(TipoOrigem.GRATUITO);
        assertThat(direitos.recurso(Recurso.REVISAO).beneficio().modo()).as("recurso ausente fica bloqueado").isEqualTo(Modo.BLOQUEADO);
        assertThat(direitos.segmentos().get(1L)).extracting(Direitos.Origem::tipo).containsExactly(TipoOrigem.GRATUITO, TipoOrigem.MANUAL);
        assertThat(direitos.segmentos()).containsKey(2L);
    }

    @Test
    void concessaoTerminaNoFimExclusivo() {
        var gratuito = plano(1, true, Map.of(), Set.of());
        var piloto = plano(2, false, Map.of(Recurso.SIMULADO, Beneficio.livre(Recurso.SIMULADO)), Set.of());
        var vencida = concedido(piloto, Concessao.Tipo.MANUAL, AGORA);
        assertThat(vencida.concessao().situacao(AGORA)).isEqualTo("ENCERRADA");
        assertThat(Direitos.de(gratuito, List.of(vencida), AGORA).recurso(Recurso.SIMULADO).beneficio().modo()).isEqualTo(Modo.BLOQUEADO);
        assertThat(Direitos.de(gratuito, List.of(vencida), AGORA.minusNanos(1000)).recurso(Recurso.SIMULADO).origem().tipo())
                .isEqualTo(TipoOrigem.MANUAL);
    }

    @Test
    void limitesEPeriodos() {
        var cinco = new Beneficio(Recurso.QUIZ, Modo.LIMITADO, 5);
        assertThat(cinco.excedidoPor(5)).isFalse();
        assertThat(cinco.excedidoPor(6)).isTrue();
        assertThat(new Beneficio(Recurso.QUIZ, Modo.BLOQUEADO, 9).limite()).isNull();
        assertThat(Beneficio.livre(Recurso.QUIZ).melhorQue(cinco)).isTrue();
        assertThat(cinco.melhorQue(Beneficio.livre(Recurso.QUIZ))).isFalse();
        assertThatThrownBy(() -> new Beneficio(Recurso.QUIZ, Modo.LIMITADO, 0)).isInstanceOf(ConflitoDeAcesso.class);

        var fevereiro = ZonedDateTime.of(2028, 2, 29, 23, 30, 0, 0, ZoneId.of("America/Sao_Paulo"));
        assertThat(Janela.MES.inicio(fevereiro).toLocalDate()).hasToString("2028-02-01");
        assertThat(Janela.MES.fim(fevereiro).toLocalDate()).hasToString("2028-03-01");
        assertThat(Janela.DIA.fim(fevereiro).toLocalDate()).hasToString("2028-03-01");
        assertThat(Janela.TOTAL.inicio(fevereiro)).isNull();
    }

    @Test
    void planoGratuitoNaoPodeSerDesativadoEEdicaoConfereARevisao() {
        assertThatThrownBy(() -> new Plano(1, Publico.ALUNO, "G", "", true, false, false, false, 0, Map.of(), Set.of()))
                .isInstanceOf(ConflitoDeAcesso.class);
        var p = plano(2, false, Map.of(), Set.of());
        var todos = Recurso.de(Publico.ALUNO).stream().map(Beneficio::livre).toList();
        assertThatThrownBy(() -> p.editar("N", "", true, false, false, todos, Set.of(), 3)).hasMessageContaining("mudou");
        assertThatThrownBy(() -> p.editar("N", "", true, false, false, List.of(Beneficio.livre(Recurso.TURMA)), Set.of(), 0))
                .hasMessageContaining("não faz parte");
        assertThat(p.editar("N", "", true, false, false, todos, Set.of(1L), 0).revisao()).isEqualTo(1);
        assertThat(p.editar("N", "", true, true, false, todos, Set.of(1L), 0).piloto()).isTrue();
        assertThatThrownBy(() -> new Plano(1, Publico.ALUNO, "G", "", true, true, true, false, 0, Map.of(), Set.of()))
                .hasMessageContaining("piloto");
    }

    @Test
    void vagaDaInstituicaoLiberaTudoEOsSegmentosDoContratoAteOFim() {
        var gratuito = plano(1, true, Map.of(Recurso.SIMULADO, new Beneficio(Recurso.SIMULADO, Modo.LIMITADO, 5)), Set.of(1L));
        var vaga = new Direitos.Vaga(9, "Hospital", Publico.ALUNO, AGORA.plusSeconds(3600), Set.of(1L, 3L));
        var direitos = Direitos.de(gratuito, List.of(), vaga, AGORA);

        assertThat(direitos.recursos()).allSatisfy(r -> {
            assertThat(r.beneficio().modo()).isEqualTo(Modo.LIVRE);
            assertThat(r.origem().tipo()).isEqualTo(TipoOrigem.INSTITUICAO);
            assertThat(r.origem().instituicao()).isEqualTo(9L);
            assertThat(r.origem().nome()).isEqualTo("Hospital");
        });
        assertThat(direitos.segmentos().get(1L)).extracting(Direitos.Origem::tipo).containsExactly(TipoOrigem.GRATUITO, TipoOrigem.INSTITUICAO);
        assertThat(direitos.segmentos()).containsKey(3L);

        assertThat(Direitos.de(gratuito, List.of(), vaga, vaga.fim()).recurso(Recurso.SIMULADO).beneficio().limite())
                .as("o fim é exclusivo").isEqualTo(5);
        var professor = new Direitos.Vaga(9, "Hospital", Publico.PROFESSOR, AGORA.plusSeconds(3600), Set.of(3L));
        assertThat(Direitos.de(gratuito, List.of(), professor, AGORA).segmentos()).as("vaga de outro público").doesNotContainKey(3L);
    }

    @Test
    void entreFontesIguaisADeFimMaisDistanteExplica() {
        var gratuito = plano(1, true, Map.of(), Set.of());
        var piloto = plano(2, false, Map.of(Recurso.QUIZ, Beneficio.livre(Recurso.QUIZ)), Set.of());
        var curta = new Direitos.Vaga(9, "Hospital", Publico.ALUNO, AGORA.plusSeconds(60), Set.of());
        var longa = new Direitos.Vaga(9, "Hospital", Publico.ALUNO, AGORA.plusSeconds(7200), Set.of());
        var liberacao = List.of(concedido(piloto, Concessao.Tipo.MANUAL, AGORA.plusSeconds(3600)));

        assertThat(Direitos.de(gratuito, liberacao, curta, AGORA).recurso(Recurso.QUIZ).origem().tipo()).isEqualTo(TipoOrigem.MANUAL);
        assertThat(Direitos.de(gratuito, liberacao, longa, AGORA).recurso(Recurso.QUIZ).origem().tipo()).isEqualTo(TipoOrigem.INSTITUICAO);
    }
}
