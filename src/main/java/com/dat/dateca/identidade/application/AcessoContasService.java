package com.dat.dateca.identidade.application;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
class AcessoContasService implements AcessoContas {
    private final ContasReservaveis contas;
    private final EnvioDeLinks links;

    @Override
    @Transactional(readOnly = true)
    public Optional<SituacaoAcesso> consultar(long contaId) {
        return contas.buscar(contaId).map(AcessoContasService::situacao);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public SituacaoAcesso reservar(long contaId) {
        return situacao(reservada(contaId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Transicao aplicar(PedidoAcesso pedido) {
        var conta = reservada(pedido.contaId());
        var anterior = situacao(conta);
        String efeito = "";
        switch (pedido.acao()) {
            case BLOQUEAR, DESBLOQUEAR -> {
                boolean bloquear = pedido.acao() == AcaoAcesso.BLOQUEAR;
                if (conta.isBloqueado() == bloquear) throw new TransicaoInvalida("A conta já está nessa situação.");
                conta.setBloqueado(bloquear);
                conta.revogar();
            }
            case REVOGAR -> conta.revogar();
            case CONVIDAR, RECUPERAR -> {
                boolean convite = pedido.acao() == AcaoAcesso.CONVIDAR;
                if (pedido.destino() == null || pedido.destino().isBlank() || conta.isBloqueado()
                        || convite != conta.isConvitePendente())
                    throw new TransicaoInvalida("Confira a conta e o e-mail cadastrado.");
                links.enviarLink(conta, pedido.destino(), convite);
                efeito = convite ? " · convite enviado" : " · recuperação enviada";
            }
        }
        contas.gravar();
        LoggerFactory.getLogger("dateca.audit").info("event=access_{} actor={} target={}",
                pedido.acao().name().toLowerCase(), pedido.autorId(), conta.getId());
        return new Transicao(anterior, situacao(conta), efeito);
    }

    private User reservada(long contaId) {
        return contas.reservar(contaId).filter(conta -> conta.getRoles() != RoleEnum.ADMIN)
                .orElseThrow(AcessoNegado::new);
    }

    static SituacaoAcesso situacao(User conta) {
        return new SituacaoAcesso(conta.getId(), conta.getLogin(), Papel.valueOf(conta.getRoles().name()),
                conta.isBloqueado(), conta.isConvitePendente(), conta.getRevisaoAcesso());
    }
}
