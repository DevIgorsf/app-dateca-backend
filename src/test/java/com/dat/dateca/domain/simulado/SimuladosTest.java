package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.exam.domain.ExamQuestion;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SimuladosTest {

    @Test
    void mesmaQuestaoImportadaEmDuasProvasEntraUmaVezSo() {
        ExamQuestion origem = new ExamQuestion();
        ReflectionTestUtils.setField(origem, "id", UUID.randomUUID());
        ProvaQuestao daProvaA = questao("Álgebra", origem);
        ProvaQuestao daProvaB = questao("Álgebra", origem);
        ProvaQuestao escrita = questao("Álgebra", null);

        assertThat(Simulados.agruparPorOrigem(List.of(daProvaA, daProvaB, escrita))).hasSize(2);
        List<UUID> sorteadas = Simulados.sortear(List.of(daProvaA, daProvaB, escrita), 10, new Random(7));
        assertThat(sorteadas).hasSize(2).contains(escrita.getId()).doesNotHaveDuplicates();
    }

    @Test
    void sorteiaNoMaximoAQuantidadePedida() {
        List<ProvaQuestao> pool = List.of(questao("A", null), questao("A", null), questao("A", null));

        assertThat(Simulados.sortear(pool, 2, new Random(1))).hasSize(2).doesNotHaveDuplicates();
        assertThat(Simulados.sortear(List.of(), 5, new Random(1))).isEmpty();
    }

    @Test
    void filtraPorDisciplinaETopico() {
        ProvaQuestao algebra = questao("Álgebra", null);

        assertThat(Simulados.combina(algebra, null, null)).isTrue();
        assertThat(Simulados.combina(algebra, "Álgebra", "Álgebra")).isTrue();
        assertThat(Simulados.combina(algebra, "Física", null)).isFalse();
        assertThat(Simulados.combina(algebra, null, "Funções")).isFalse();
    }

    @Test
    void questaoQueSumiuDaProvaFicaForaDoTotal() {
        UUID mantida = UUID.randomUUID();
        UUID removida = UUID.randomUUID();
        Simulado simulado = new Simulado(UUID.randomUUID(), null, null, null, List.of(mantida, removida), null,
                Instant.parse("2026-12-16T13:00:00Z"));
        simulado.salvarRascunho(Map.of(mantida, 'B', removida, 'A'), Instant.parse("2026-12-16T13:05:00Z"));

        Map<UUID, Character> corretas = new HashMap<>();
        corretas.put(mantida, 'b');
        simulado.finalizar(corretas, Instant.parse("2026-12-16T13:06:00Z"), false);

        assertThat(simulado.getTotalQuestoes()).isEqualTo(1);
        assertThat(simulado.getAcertos()).isEqualTo(1);
    }

    @Test
    void simuladoCronometradoTemPrazoNoServidor() {
        Instant inicio = Instant.parse("2026-12-16T13:00:00Z");
        Simulado simulado = new Simulado(UUID.randomUUID(), null, null, 20, List.of(UUID.randomUUID()), null, inicio);

        assertThat(simulado.getPrazo()).isEqualTo(Instant.parse("2026-12-16T13:20:00Z"));
        assertThat(simulado.prazoResposta().aceitaRespostas(Instant.parse("2026-12-16T13:20:30Z"))).isTrue();
        assertThat(simulado.prazoResposta().expirado(Instant.parse("2026-12-16T13:20:31Z"))).isTrue();
        assertThat(new Simulado(UUID.randomUUID(), null, null, null, List.of(), null, inicio).getPrazo()).isNull();
    }

    private static ProvaQuestao questao(String disciplina, ExamQuestion origem) {
        var form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q", "a", "b", null, null, null, 'A', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        ProvaQuestao questao = new Prova(form, UUID.randomUUID(), true).getQuestoes().getFirst();
        ReflectionTestUtils.setField(questao, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(questao, "origem", origem);
        return questao;
    }
}
