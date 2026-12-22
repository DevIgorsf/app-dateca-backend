package com.dat.dateca.domain.prova;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProvaRelatorioCalculatorTest {

    private final UUID provaId = UUID.randomUUID();
    // Q1 tem só A–D; Q2 grava o gabarito em minúscula para testar a normalização.
    private final ProvaQuestao q1 = questao("Q1", "a", "b", "c", "d", null, 'A', 0);
    private final ProvaQuestao q2 = questao("Q2", "a", "b", "c", "d", "e", 'b', 1);

    @Test
    void semParticipantesDevolveEstatisticasNulasEDistribuicaoZerada() {
        var relatorio = ProvaRelatorioCalculator.calcular(provaId, List.of(q1, q2), List.of());

        assertThat(relatorio.participantes()).isZero();
        assertThat(relatorio.mediaAcertos()).isNull();
        assertThat(relatorio.medianaAcertos()).isNull();
        assertThat(relatorio.taxaAcertoGeral()).isNull();
        assertThat(relatorio.distribuicaoAcertos()).extracting(ProvaRelatorioDTO.Faixa::alunos).containsExactly(0, 0, 0);
        assertThat(relatorio.questoes()).allSatisfy(q -> {
            assertThat(q.taxaAcerto()).isNull();
            assertThat(q.indiceDiscriminacao()).isNull();
            assertThat(q.distratorMaisMarcado()).isNull();
            assertThat(q.emBranco()).isZero();
        });
    }

    @Test
    void calculaEstatisticasGeraisEPorQuestao() {
        var relatorio = ProvaRelatorioCalculator.calcular(provaId, List.of(q1, q2), List.of(
                submissao(2, 'A', 'B'),
                submissao(1, 'A', 'C'),
                submissao(1, 'C', 'B'),
                submissao(0, 'C', null),
                submissao(1, 'a', 'D')));

        assertThat(relatorio.participantes()).isEqualTo(5);
        assertThat(relatorio.mediaAcertos()).isEqualTo(1.0);
        assertThat(relatorio.medianaAcertos()).isEqualTo(1.0);
        assertThat(relatorio.maiorAcerto()).isEqualTo(2);
        assertThat(relatorio.menorAcerto()).isZero();
        assertThat(relatorio.taxaAcertoGeral()).isEqualTo(0.5);
        assertThat(relatorio.distribuicaoAcertos()).extracting(ProvaRelatorioDTO.Faixa::alunos).containsExactly(1, 3, 1);
        assertThat(relatorio.submissoesDesatualizadas()).isZero();

        var questao1 = relatorio.questoes().get(0);
        assertThat(questao1.numero()).isEqualTo(1);
        assertThat(questao1.acertos()).isEqualTo(3);
        assertThat(questao1.erros()).isEqualTo(2);
        assertThat(questao1.emBranco()).isZero();
        assertThat(questao1.taxaAcerto()).isEqualTo(0.6);
        assertThat(questao1.distratorMaisMarcado()).isEqualTo('C');
        assertThat(questao1.alternativas()).containsExactly(
                new ProvaRelatorioDTO.Alternativa('A', 3, true),
                new ProvaRelatorioDTO.Alternativa('B', 0, false),
                new ProvaRelatorioDTO.Alternativa('C', 2, false),
                new ProvaRelatorioDTO.Alternativa('D', 0, false));
        // Grupos de 27% com 5 alunos: 1 em cada. O melhor acertou e o pior errou.
        assertThat(questao1.indiceDiscriminacao()).isEqualTo(1.0);

        var questao2 = relatorio.questoes().get(1);
        assertThat(questao2.gabarito()).isEqualTo('B');
        assertThat(questao2.acertos()).isEqualTo(2);
        assertThat(questao2.erros()).isEqualTo(2);
        assertThat(questao2.emBranco()).isEqualTo(1);
        assertThat(questao2.taxaAcerto()).isEqualTo(0.4);
        // Empate entre C e D: vale a primeira letra.
        assertThat(questao2.distratorMaisMarcado()).isEqualTo('C');
    }

    @Test
    void contaSubmissoesComQuestoesQueNaoExistemMaisESemDiscriminacaoComPoucosAlunos() {
        var antiga = new ProvaSubmissao(null, null, UUID.randomUUID(),
                List.of(new ProvaResposta(UUID.randomUUID(), 'A')), 0, 0, null);

        var relatorio = ProvaRelatorioCalculator.calcular(provaId, List.of(q1, q2), List.of(
                antiga, submissao(2, 'A', 'B'), submissao(0, 'B', 'A')));

        assertThat(relatorio.submissoesDesatualizadas()).isEqualTo(1);
        assertThat(relatorio.questoes().get(0).emBranco()).isEqualTo(1);
        assertThat(relatorio.questoes()).allSatisfy(q -> assertThat(q.indiceDiscriminacao()).isNull());
    }

    private ProvaQuestao questao(String enunciado, String a, String b, String c, String d, String e, char gabarito, int ordem) {
        return new ProvaQuestao(UUID.randomUUID(), null, enunciado, a, b, c, d, e, gabarito, false, null, ordem, null, null, List.of());
    }

    private ProvaSubmissao submissao(int acertos, Character respostaQ1, Character respostaQ2) {
        List<ProvaResposta> respostas = new ArrayList<>();
        if (respostaQ1 != null) {
            respostas.add(new ProvaResposta(q1.getId(), respostaQ1));
        }
        if (respostaQ2 != null) {
            respostas.add(new ProvaResposta(q2.getId(), respostaQ2));
        }
        return new ProvaSubmissao(null, null, UUID.randomUUID(), respostas, acertos, acertos, null);
    }
}
