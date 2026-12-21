package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** AR4. Nota calculada na ordem original das alternativas, com as letras embaralhadas por aluno. */
class CorrecaoProvaTest {
    private final UUID aluno = UUID.fromString("00000000-0000-0000-0000-000000000042");
    private final Prova prova = prova();
    private final ProvaQuestao q1 = prova.getQuestoes().get(0);
    private final ProvaQuestao q2 = prova.getQuestoes().get(1);
    private final ProvaQuestao q3 = prova.getQuestoes().get(2);

    private static Prova prova() {
        var questoes = List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", null, 'C', null),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", null, 'A', null),
                new ProvaQuestaoForm("Q3", "a", "b", "c", "d", null, 'D', null));
        var form = new ProvaForm("Prova", null, "Geral", PointsEnum.HARD, null, questoes, null, null, null, null,
                VisibilidadeProva.TODOS, null);
        var prova = new Prova(form, UUID.randomUUID(), true);
        ReflectionTestUtils.setField(prova, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(prova, "embaralharAlternativas", true);
        prova.getQuestoes().forEach(q -> ReflectionTestUtils.setField(q, "id", UUID.randomUUID()));
        return prova;
    }

    private Character exibida(ProvaQuestao questao, char original) {
        return OrdemAlternativas.de(questao, aluno).exibida(original);
    }

    @Test
    void contaAcertosNaOrdemOriginalEIgnoraEmBranco() {
        char errada = q2.getCorrectAnswer() == 'A' ? 'B' : 'A';
        Map<UUID, Character> exibidas = new HashMap<>();
        exibidas.put(q1.getId(), exibida(q1, 'C'));
        exibidas.put(q2.getId(), exibida(q2, errada));

        var nota = CorrecaoProva.corrigir(prova, aluno, exibidas);

        assertThat(nota.acertos()).isEqualTo(1);
        assertThat(nota.pontuacao()).isEqualTo(PointsEnum.HARD.getKey());
        assertThat(nota.respostas()).extracting(ProvaResposta::getProvaQuestaoId, ProvaResposta::getRespostaEscolhida)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(q1.getId(), 'C'),
                        org.assertj.core.groups.Tuple.tuple(q2.getId(), errada));
    }

    @Test
    void todasCertasPontuamPeloPesoDaDificuldade() {
        var nota = CorrecaoProva.corrigir(prova, aluno, Map.of(q1.getId(), exibida(q1, 'C'),
                q2.getId(), exibida(q2, 'A'), q3.getId(), exibida(q3, 'D')));
        assertThat(nota.acertos()).isEqualTo(3);
        assertThat(nota.pontuacao()).isEqualTo(3 * PointsEnum.HARD.getKey());
    }

    @Test
    void recusaQuestaoRepetidaDesconhecidaOuAlternativaInexistente() {
        assertThatThrownBy(() -> CorrecaoProva.ler(prova, List.of(new ProvaRespostaForm(q1.getId(), 'A'),
                new ProvaRespostaForm(q1.getId(), 'B')), aluno))
                .isInstanceOf(ProvaInvalidaException.class).hasMessageContaining("repetida");
        assertThatThrownBy(() -> CorrecaoProva.ler(prova, List.of(new ProvaRespostaForm(UUID.randomUUID(), 'A')), aluno))
                .isInstanceOf(ProvaConflitoException.class).hasMessageContaining("atualizada");
        assertThatThrownBy(() -> CorrecaoProva.ler(prova, List.of(new ProvaRespostaForm(q1.getId(), 'E')), aluno))
                .isInstanceOf(ProvaInvalidaException.class);
        assertThat(CorrecaoProva.ler(prova, List.of(new ProvaRespostaForm(q1.getId(), 'b')), aluno))
                .containsEntry(q1.getId(), 'b');
    }

    @Test
    void rascunhoDescartaSoQuestoesQueSairamDaProva() {
        var tentativa = new ProvaTentativa(prova, aluno, Instant.parse("2026-12-20T12:00:00Z"));
        tentativa.salvarRascunho(Map.of(q1.getId(), 'A', UUID.randomUUID(), 'B'), Instant.parse("2026-12-20T12:01:00Z"));

        assertThat(CorrecaoProva.validasDoRascunho(prova, tentativa)).containsOnlyKeys(q1.getId());
    }
}
