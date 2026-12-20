package com.dat.dateca.identidade.contracts;

import java.util.Optional;

/** Ações administrativas sobre contas, executadas pelo dono dos dados de acesso. */
public interface AcessoContas {
    Optional<SituacaoAcesso> consultar(long contaId);

    /**
     * Bloqueia a conta para alteração até o fim da transação em curso, que é obrigatória.
     *
     * @throws AcessoNegado se a conta não existir ou for administradora
     */
    SituacaoAcesso reservar(long contaId);

    /**
     * Reserva a conta, se ainda não estiver reservada, e aplica a ação na transação em curso.
     * Bloquear, desbloquear e revogar invalidam as sessões e os links anteriores.
     *
     * @throws AcessoNegado se a conta não existir ou for administradora
     * @throws TransicaoInvalida se a situação atual não admitir a ação
     */
    Transicao aplicar(PedidoAcesso pedido);
}
