package com.dat.dateca.suporte.domain;

import com.dat.dateca.academico.contracts.PerfilAcademico;
import com.dat.dateca.academico.contracts.VinculoConta;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.SituacaoAcesso;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AtendimentoTest {
    private static final SituacaoAcesso ATIVA = new SituacaoAcesso(7, "2024001", Papel.STUDENT, false, false, 3);

    @Test
    void mascaraSomenteEnderecoValido() {
        assertThat(Atendimento.mascarar("ana@example.org")).isEqualTo("a***@example.org");
        assertThat(Atendimento.mascarar("sem-arroba")).isNull();
        assertThat(Atendimento.mascarar("a b@example.org")).isNull();
        assertThat(Atendimento.mascarar(null)).isNull();
    }

    @Test
    void descreveEstadoComRevisao() {
        assertThat(Atendimento.estado(ATIVA)).isEqualTo("Ativa · acesso 3");
        assertThat(Atendimento.estado(new SituacaoAcesso(7, "x", Papel.STUDENT, true, true, 4)))
                .isEqualTo("Bloqueada · acesso 4");
        assertThat(Atendimento.estado(new SituacaoAcesso(7, "x", Papel.PROFESSOR, false, true, 0)))
                .isEqualTo("Convite pendente · acesso 0");
    }

    @Test
    void exigeMotivoSemContarEspacos() {
        assertThat(Atendimento.motivo("  Pedido do titular  ")).isEqualTo("Pedido do titular");
        assertThatThrownBy(() -> Atendimento.motivo("  abcd  ")).isInstanceOf(ConflitoAtendimento.class);
        assertThatThrownBy(() -> Atendimento.motivo(null)).isInstanceOf(ConflitoAtendimento.class);
    }

    @Test
    void vinculoExigePerfilExclusivoEMatriculaIgualAoLogin() {
        assertThat(Atendimento.vinculoConsistente(ATIVA, new VinculoConta("2024001", "a@b.c", true))).isTrue();
        assertThat(Atendimento.vinculoConsistente(ATIVA, new VinculoConta("2024001", "a@b.c", false))).isFalse();
        assertThat(Atendimento.vinculoConsistente(ATIVA, new VinculoConta("2024002", "a@b.c", true))).isFalse();
        assertThat(Atendimento.vinculoConsistente(ATIVA, new VinculoConta(null, null, true))).isFalse();
    }

    @Test
    void revisaoExibidaPrecisaSerAtual() {
        var vinculo = new VinculoConta("2024001", "a@b.c", true);
        Atendimento.conferir(ATIVA, vinculo, 3);
        assertThatThrownBy(() -> Atendimento.conferir(ATIVA, vinculo, 2))
                .isInstanceOf(ConflitoAtendimento.class).hasMessageContaining("atualize a ficha");
    }

    @Test
    void perfilAcademicoCorrespondeAoPapel() {
        assertThat(Atendimento.perfil(Papel.STUDENT)).isEqualTo(PerfilAcademico.ALUNO);
        assertThat(Atendimento.perfil(Papel.PROFESSOR)).isEqualTo(PerfilAcademico.PROFESSOR);
        assertThatThrownBy(() -> Atendimento.perfil(Papel.ADMIN)).isInstanceOf(IllegalArgumentException.class);
    }
}
