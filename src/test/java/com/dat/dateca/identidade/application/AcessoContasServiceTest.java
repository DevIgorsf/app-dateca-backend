package com.dat.dateca.identidade.application;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Regras de transição sem Spring nem banco. A transação e o bloqueio de linha são cobertos na integração. */
class AcessoContasServiceTest {
    private final Map<Long, User> banco = new HashMap<>();
    private final List<String> enviados = new ArrayList<>();
    private int gravacoes;

    private final AcessoContasService servico = new AcessoContasService(new ContasReservaveis() {
        public Optional<User> buscar(long id) { return Optional.ofNullable(banco.get(id)); }
        public Optional<User> reservar(long id) { return Optional.ofNullable(banco.get(id)); }
        public void gravar() { gravacoes++; }
    }, (conta, destino, convite) -> enviados.add(conta.getId() + ":" + destino + ":" + convite));

    private User conta(long id, RoleEnum papel) {
        var conta = new User(id, "10" + id, "hash", papel);
        banco.put(id, conta);
        return conta;
    }

    private Transicao aplicar(long id, AcaoAcesso acao, String destino) {
        return servico.aplicar(new PedidoAcesso(id, 99, acao, destino));
    }

    @Test
    void bloquearEDesbloquearInvalidamSessoes() {
        var conta = conta(1, RoleEnum.STUDENT);
        var bloqueio = aplicar(1, AcaoAcesso.BLOQUEAR, null);
        assertThat(bloqueio.anterior().bloqueada()).isFalse();
        assertThat(bloqueio.posterior().bloqueada()).isTrue();
        assertThat(bloqueio.posterior().revisao()).isEqualTo(1);
        assertThatThrownBy(() -> aplicar(1, AcaoAcesso.BLOQUEAR, null)).isInstanceOf(TransicaoInvalida.class);
        var desbloqueio = aplicar(1, AcaoAcesso.DESBLOQUEAR, null);
        assertThat(desbloqueio.posterior().bloqueada()).isFalse();
        assertThat(conta.getRevisaoAcesso()).as("desbloquear não restaura sessões anteriores").isEqualTo(2);
        assertThat(gravacoes).isEqualTo(2);
    }

    @Test
    void revogarNaoBloqueia() {
        conta(2, RoleEnum.PROFESSOR);
        var transicao = aplicar(2, AcaoAcesso.REVOGAR, null);
        assertThat(transicao.posterior().bloqueada()).isFalse();
        assertThat(transicao.posterior().revisao()).isEqualTo(1);
        assertThat(transicao.efeito()).isEmpty();
    }

    @Test
    void contaAusenteOuAdministradoraNaoEAtendida() {
        conta(3, RoleEnum.ADMIN);
        assertThatThrownBy(() -> servico.reservar(3)).isInstanceOf(AcessoNegado.class);
        assertThatThrownBy(() -> aplicar(3, AcaoAcesso.REVOGAR, null)).isInstanceOf(AcessoNegado.class);
        assertThatThrownBy(() -> servico.reservar(404)).isInstanceOf(AcessoNegado.class);
        assertThat(banco.get(3L).getRevisaoAcesso()).isZero();
    }

    @Test
    void conviteSomenteParaCadastroPendenteERecuperacaoSomenteParaContaAtiva() {
        var pendente = conta(4, RoleEnum.PROFESSOR);
        pendente.setConvitePendente(true);
        assertThatThrownBy(() -> aplicar(4, AcaoAcesso.RECUPERAR, "p@example.org")).isInstanceOf(TransicaoInvalida.class);
        assertThatThrownBy(() -> aplicar(4, AcaoAcesso.CONVIDAR, " ")).isInstanceOf(TransicaoInvalida.class);
        assertThat(aplicar(4, AcaoAcesso.CONVIDAR, "p@example.org").efeito()).isEqualTo(" · convite enviado");

        var ativa = conta(5, RoleEnum.STUDENT);
        assertThatThrownBy(() -> aplicar(5, AcaoAcesso.CONVIDAR, "a@example.org")).isInstanceOf(TransicaoInvalida.class);
        assertThat(aplicar(5, AcaoAcesso.RECUPERAR, "a@example.org").efeito()).isEqualTo(" · recuperação enviada");
        ativa.setBloqueado(true);
        assertThatThrownBy(() -> aplicar(5, AcaoAcesso.RECUPERAR, "a@example.org")).isInstanceOf(TransicaoInvalida.class);

        assertThat(enviados).containsExactly("4:p@example.org:true", "5:a@example.org:false");
    }

    @Test
    void situacaoNaoExpoeLoginNoTexto() {
        conta(6, RoleEnum.STUDENT);
        assertThat(servico.consultar(6).orElseThrow().toString()).doesNotContain("106");
        assertThat(servico.consultar(7)).isEmpty();
    }
}
