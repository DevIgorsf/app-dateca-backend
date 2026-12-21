package com.dat.dateca.domain.desempenho;

import com.dat.dateca.avaliacoes.contracts.EntregaDeProva;
import com.dat.dateca.avaliacoes.contracts.QuestaoAplicada;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class DesempenhoQuestaoTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final Instant TARDE = Instant.parse("2026-12-10T18:00:00Z");

    @Test
    void gravaUmaLinhaPorQuestaoContandoBrancoComoErro() {
        var questoes = questoes(3);
        var entrega = entrega(questoes, TARDE, Map.of(questoes.get(0).id(), 'a', questoes.get(1).id(), 'B'));

        List<DesempenhoQuestao> linhas = DesempenhoService.linhasDaEntrega(entrega, SAO_PAULO);

        assertThat(linhas).hasSize(3);
        assertThat(linhas).extracting(DesempenhoQuestao::isAcertou).containsExactly(true, false, false);
        assertThat(linhas).extracting(DesempenhoQuestao::isRespondida).containsExactly(true, true, false);
        assertThat(linhas).allSatisfy(l -> {
            assertThat(l.getTopico()).isEqualTo("Óptica");
            assertThat(l.getDisciplina()).isEqualTo("Física");
            assertThat(l.getFonte()).isEqualTo(FonteDesempenho.PROVA);
            assertThat(l.getReferenciaId()).isEqualTo(entrega.id());
            assertThat(l.getStudentId()).isEqualTo(entrega.alunoId());
        });
    }

    @Test
    void diaDaRespostaUsaOFusoDosAlunosENaoUtc() {
        // 02:30 em UTC ainda é dia 15 em São Paulo.
        var respondida = Instant.parse("2026-12-16T02:30:00Z");
        var questoes = questoes(1);
        var linha = DesempenhoService.linhasDaEntrega(
                entrega(questoes, respondida, Map.of(questoes.getFirst().id(), 'A')), SAO_PAULO).getFirst();

        assertThat(linha.getDia()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(linha.getRespondidoEm()).isEqualTo(respondida);
    }

    @Test
    void ignoraEntregaDeProvaEditadaDepoisDaResposta() {
        assertThat(DesempenhoService.linhasDaEntrega(entrega(questoes(2), TARDE, Map.of(UUID.randomUUID(), 'A')),
                SAO_PAULO)).isEmpty();
    }

    @Test
    void entregaTodaEmBrancoAindaRegistraOsErros() {
        assertThat(DesempenhoService.linhasDaEntrega(entrega(questoes(2), TARDE, Map.of()), SAO_PAULO))
                .hasSize(2)
                .noneMatch(DesempenhoQuestao::isAcertou);
    }

    private static List<QuestaoAplicada> questoes(int quantidade) {
        var prova = UUID.randomUUID();
        return IntStream.range(0, quantidade).mapToObj(i -> new QuestaoAplicada(UUID.randomUUID(), prova, "Prova",
                "  Física ", null, "Óptica", "Q" + i, null, 'A', false, Set.of('A', 'B'), null)).toList();
    }

    private static EntregaDeProva entrega(List<QuestaoAplicada> questoes, Instant quando, Map<UUID, Character> respostas) {
        return new EntregaDeProva(UUID.randomUUID(), UUID.randomUUID(), quando, respostas, questoes);
    }
}
