package com.dat.dateca.domain.simulado;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static com.dat.dateca.domain.simulado.FiltroSimulado.Situacao.ERRADAS;
import static com.dat.dateca.domain.simulado.FiltroSimulado.Situacao.NAO_RESPONDIDAS;
import static org.assertj.core.api.Assertions.assertThat;

class SimuladosTest {

    private static final FiltroSimulado TUDO = new FiltroSimulado(null, null, null, null, null, null);

    @Test
    void mesmaQuestaoEmDuasProvasEntraUmaVezSo() {
        UUID chave = UUID.randomUUID();
        var a = questao(chave, "Clínica", "Cardiologia", "USP", 2024, null);
        var b = questao(chave, "Clínica", "Cardiologia", "UNICAMP", 2025, null);
        var c = questao(UUID.randomUUID(), "Cirurgia", null, "USP", 2025, null);

        assertThat(Simulados.sortear(List.of(a, b, c), 10, new Random(7))).hasSize(2).contains(c.id());
        assertThat(Simulados.sortear(List.of(a, c), 1, new Random(1))).hasSize(1);
        assertThat(Simulados.sortear(List.of(), 5, new Random(1))).isEmpty();
        assertThat(Simulados.opcoes(List.of(a, b, c), TUDO).questoesDisponiveis()).isEqualTo(2);
    }

    @Test
    void combinaTodosOsFiltros() {
        var q = questao(UUID.randomUUID(), "Clínica", "Cardiologia", "USP", 2024, false);
        assertThat(Simulados.combina(q, TUDO)).isTrue();
        assertThat(Simulados.combina(q, new FiltroSimulado("Clínica", "Cardiologia", " ", "usp", 2024, ERRADAS))).isTrue();
        assertThat(Simulados.combina(q, new FiltroSimulado(null, null, "Arritmia", null, null, null))).isFalse();
        assertThat(Simulados.combina(q, new FiltroSimulado(null, null, null, null, 2023, null))).isFalse();
        assertThat(Simulados.combina(q, new FiltroSimulado(null, null, null, null, null, NAO_RESPONDIDAS))).isFalse();
    }

    @Test
    void opcoesConsideramOsOutrosFiltrosEAsAreasPodemSerTrocadas() {
        var opcoes = Simulados.opcoes(List.of(
                questao(UUID.randomUUID(), "Clínica", "Cardiologia", "USP", 2024, true),
                questao(UUID.randomUUID(), "Clínica", "Nefrologia", "usp", 2025, false),
                questao(UUID.randomUUID(), "Cirurgia", "Trauma", "ENARE", 2025, null)),
                new FiltroSimulado("Clínica", null, null, null, null, null));

        assertThat(opcoes.questoesNoBanco()).isEqualTo(3);
        assertThat(opcoes.questoesDisponiveis()).isEqualTo(2);
        assertThat(opcoes.disciplinas()).extracting(SimuladoOpcoesDTO.Opcao::nome).containsExactly("Cirurgia", "Clínica");
        assertThat(opcoes.especialidades()).extracting(SimuladoOpcoesDTO.Opcao::nome).containsExactly("Cardiologia", "Nefrologia");
        assertThat(opcoes.bancas()).containsExactly(new SimuladoOpcoesDTO.Opcao("USP", 2));
        assertThat(opcoes.anos()).extracting(SimuladoOpcoesDTO.Opcao::nome).containsExactly("2025", "2024");
        assertThat(opcoes.situacoes()).containsExactly(new SimuladoOpcoesDTO.Opcao("ERRADAS", 1));
    }

    @Test
    void questaoQueSumiuDaProvaFicaForaDoTotal() {
        UUID mantida = UUID.randomUUID();
        UUID removida = UUID.randomUUID();
        Simulado simulado = new Simulado(UUID.randomUUID(), TUDO, null, List.of(mantida, removida),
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
        Simulado simulado = new Simulado(UUID.randomUUID(), TUDO, 20, List.of(UUID.randomUUID()), inicio);

        assertThat(simulado.getPrazo()).isEqualTo(Instant.parse("2026-12-16T13:20:00Z"));
        assertThat(simulado.prazoResposta().aceitaRespostas(Instant.parse("2026-12-16T13:20:30Z"))).isTrue();
        assertThat(simulado.prazoResposta().expirado(Instant.parse("2026-12-16T13:20:31Z"))).isTrue();
        assertThat(new Simulado(UUID.randomUUID(), TUDO, null, List.of(), inicio).getPrazo()).isNull();
    }

    private static Simulados.Candidata questao(UUID chave, String disciplina, String especialidade, String banca,
                                               Integer ano, Boolean acertou) {
        return new Simulados.Candidata(UUID.randomUUID(), chave, disciplina, especialidade, null, banca, ano, acertou);
    }
}
