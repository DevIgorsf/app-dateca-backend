package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaResposta;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.exam.domain.ExamQuestion;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DesempenhoQuestaoTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test
    void topicoVemDaQuestaoImportadaDepoisDaDisciplinaDepoisDoPadrao() {
        Prova prova = prova("  Cálculo   I ", 1);
        ProvaQuestao questao = prova.getQuestoes().getFirst();

        assertThat(DesempenhoQuestao.topicoDe(questao)).isEqualTo("Cálculo I");

        questao.vincularOrigem(origemComTopico("   "));
        assertThat(DesempenhoQuestao.topicoDe(questao)).isEqualTo("Cálculo I");

        questao.vincularOrigem(origemComTopico(" Derivadas "));
        assertThat(DesempenhoQuestao.topicoDe(questao)).isEqualTo("Derivadas");

        Prova semDisciplina = prova(" ", 1);
        assertThat(DesempenhoQuestao.topicoDe(semDisciplina.getQuestoes().getFirst()))
                .isEqualTo(DesempenhoQuestao.SEM_TOPICO);
    }

    @Test
    void gravaUmaLinhaPorQuestaoContandoBrancoComoErro() {
        Prova prova = prova("Física", 3);
        List<ProvaQuestao> q = prova.getQuestoes();
        ProvaSubmissao submissao = submissao(prova, LocalDateTime.of(2026, 12, 10, 15, 0),
                new ProvaResposta(q.get(0).getId(), 'a'),
                new ProvaResposta(q.get(1).getId(), 'B'));

        List<DesempenhoQuestao> linhas = DesempenhoService.linhasDaSubmissao(submissao, SAO_PAULO, SAO_PAULO);

        assertThat(linhas).hasSize(3);
        assertThat(linhas).extracting(DesempenhoQuestao::isAcertou).containsExactly(true, false, false);
        assertThat(linhas).extracting(DesempenhoQuestao::isRespondida).containsExactly(true, true, false);
        assertThat(linhas).allSatisfy(l -> {
            assertThat(l.getTopico()).isEqualTo("Física");
            assertThat(l.getDisciplina()).isEqualTo("Física");
            assertThat(l.getFonte()).isEqualTo(FonteDesempenho.PROVA);
            assertThat(l.getReferenciaId()).isEqualTo(submissao.getId());
            assertThat(l.getStudentId()).isEqualTo(submissao.getStudentId());
        });
    }

    @Test
    void diaDaRespostaUsaOFusoDosAlunosENaoODaJvm() {
        Prova prova = prova("Física", 1);
        // 02:30 em UTC (fuso do container) ainda é dia 15 em São Paulo.
        ProvaSubmissao submissao = submissao(prova, LocalDateTime.of(2026, 12, 16, 2, 30),
                new ProvaResposta(prova.getQuestoes().getFirst().getId(), 'A'));

        DesempenhoQuestao linha = DesempenhoService.linhasDaSubmissao(submissao, ZoneOffset.UTC, SAO_PAULO).getFirst();

        assertThat(linha.getDia()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(linha.getRespondidoEm()).isEqualTo(LocalDateTime.of(2026, 12, 16, 2, 30).toInstant(ZoneOffset.UTC));
    }

    @Test
    void ignoraSubmissaoDeProvaEditadaDepoisDaResposta() {
        Prova prova = prova("Física", 2);
        ProvaSubmissao submissao = submissao(prova, LocalDateTime.of(2026, 12, 10, 15, 0),
                new ProvaResposta(UUID.randomUUID(), 'A'));

        assertThat(DesempenhoService.linhasDaSubmissao(submissao, SAO_PAULO, SAO_PAULO)).isEmpty();
    }

    @Test
    void submissaoTodaEmBrancoAindaRegistraOsErros() {
        Prova prova = prova("Física", 2);
        ProvaSubmissao submissao = submissao(prova, LocalDateTime.of(2026, 12, 10, 15, 0));

        assertThat(DesempenhoService.linhasDaSubmissao(submissao, SAO_PAULO, SAO_PAULO))
                .hasSize(2)
                .noneMatch(DesempenhoQuestao::isAcertou);
    }

    private static Prova prova(String disciplina, int quantidade) {
        List<ProvaQuestaoForm> questoes = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            questoes.add(new ProvaQuestaoForm("Q" + i, "a", "b", "c", "d", "e", 'A', null));
        }
        ProvaForm form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null, questoes,
                null, null, null, null, VisibilidadeProva.TODOS, null);
        Prova prova = new Prova(form, UUID.randomUUID(), true);
        ReflectionTestUtils.setField(prova, "id", UUID.randomUUID());
        prova.getQuestoes().forEach(q -> ReflectionTestUtils.setField(q, "id", UUID.randomUUID()));
        return prova;
    }

    private static ExamQuestion origemComTopico(String topico) {
        ExamQuestion origem = new ExamQuestion(1, "Enunciado", 'A', 1, 0);
        origem.setTopic(topico);
        return origem;
    }

    private static ProvaSubmissao submissao(Prova prova, LocalDateTime respondidoEm, ProvaResposta... respostas) {
        List<ProvaResposta> lista = new ArrayList<>();
        Collections.addAll(lista, respostas);
        return new ProvaSubmissao(UUID.randomUUID(), prova, UUID.randomUUID(), lista, 0, 0, respondidoEm);
    }
}
