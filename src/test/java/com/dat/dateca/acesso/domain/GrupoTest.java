package com.dat.dateca.acesso.domain;

import com.dat.dateca.acesso.domain.Direitos.Concedido;
import com.dat.dateca.acesso.domain.Direitos.TipoOrigem;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrupoTest {
    private static final Instant AGORA = Instant.parse("2027-02-28T15:00:00Z");

    @Test
    void codigoSemLetrasAmbiguasEDigitadoDeQualquerJeito() {
        var sorteio = new SplittableRandom(7);
        for (int i = 0; i < 200; i++) {
            String codigo = Grupo.novoCodigo(sorteio);
            assertThat(codigo).hasSize(Grupo.TAMANHO_DO_CODIGO).doesNotContainPattern("[01OIL]");
            assertThat(Grupo.normalizar(codigo.substring(0, 4).toLowerCase() + "-" + codigo.substring(4) + " ")).contains(codigo);
        }
        assertThat(Grupo.normalizar("ABCD-EFG")).isEmpty();
        assertThat(Grupo.normalizar("ABCDEFG0")).as("zero não faz parte do alfabeto").isEmpty();
        assertThat(Grupo.normalizar(null)).isEmpty();
    }

    @Test
    void cincoPessoasContandoOTitular() {
        var grupo = new Grupo(1, "ABCDEFGH", List.of());
        for (long conta = 2; conta <= 5; conta++) grupo = grupo.admitir(conta, AGORA);
        assertThat(grupo.pessoas()).isEqualTo(Grupo.PESSOAS);
        assertThat(grupo.cheio()).isTrue();
        var cheio = grupo;
        assertThatThrownBy(() -> cheio.admitir(6, AGORA)).isInstanceOf(ConflitoDeAcesso.class).hasMessageContaining("5 pessoas");
        assertThatThrownBy(() -> cheio.admitir(3, AGORA)).hasMessageContaining("já faz parte");
        assertThatThrownBy(() -> new Grupo(1, "ABCDEFGH", List.of()).admitir(1, AGORA)).hasMessageContaining("próprio grupo");

        var comVaga = grupo.remover(3);
        assertThat(comVaga.temMembro(3)).isFalse();
        assertThat(comVaga.admitir(6, AGORA).pessoas()).isEqualTo(5);
        assertThatThrownBy(() -> comVaga.remover(3)).hasMessageContaining("não faz parte");
    }

    @Test
    void soPlanoDeAlunoLiberadoManualmentePodeSerEmGrupo() {
        assertThatThrownBy(() -> new Plano(1, Publico.ALUNO, "G", "", true, true, false, true, 0, Map.of(), Set.of()))
                .hasMessageContaining("em grupo");
        assertThatThrownBy(() -> new Plano(2, Publico.PROFESSOR, "P", "", false, true, false, true, 0, Map.of(), Set.of()))
                .hasMessageContaining("em grupo");
    }

    @Test
    void membroRecebeSoOsPlanosEmGrupoVigentesDoTitular() {
        var gratuito = plano(1, true, false, Modo.BLOQUEADO);
        var emGrupo = plano(2, false, true, Modo.LIVRE);
        var individual = plano(3, false, false, Modo.LIVRE);
        Instant fim = AGORA.plusSeconds(3600);

        var membro = Direitos.de(gratuito, List.of(), null, List.of(concedido(individual, fim), concedido(emGrupo, fim)), AGORA);
        assertThat(membro.recurso(Recurso.SIMULADO).origem().tipo()).isEqualTo(TipoOrigem.GRUPO);
        assertThat(membro.recurso(Recurso.SIMULADO).origem().concessao()).as("a liberação é do titular").isNull();
        assertThat(membro.recurso(Recurso.SIMULADO).origem().fim()).isEqualTo(fim);

        var individualSo = Direitos.de(gratuito, List.of(), null, List.of(concedido(individual, fim)), AGORA);
        assertThat(individualSo.recurso(Recurso.SIMULADO).origem().tipo()).isEqualTo(TipoOrigem.GRATUITO);
        var encerrado = Direitos.de(gratuito, List.of(), null, List.of(concedido(emGrupo, AGORA)), AGORA);
        assertThat(encerrado.recurso(Recurso.SIMULADO).beneficio().modo()).as("fim exclusivo").isEqualTo(Modo.BLOQUEADO);
    }

    private static Plano plano(long id, boolean gratuito, boolean grupo, Modo simulado) {
        return new Plano(id, Publico.ALUNO, "P" + id, "", gratuito, true, false, grupo, 0,
                Map.of(Recurso.SIMULADO, new Beneficio(Recurso.SIMULADO, simulado, null)), Set.of(1L));
    }

    private static Concedido concedido(Plano plano, Instant fim) {
        return new Concedido(new Concessao(plano.id() * 10, 9, plano.id(), Concessao.Tipo.MANUAL, "m", AGORA.minusSeconds(60),
                fim, 1L, null, null, null), plano);
    }
}
