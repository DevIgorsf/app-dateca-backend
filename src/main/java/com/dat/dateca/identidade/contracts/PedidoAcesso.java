package com.dat.dateca.identidade.contracts;

/** Ação administrativa sobre uma conta. O destino é o e-mail confirmado e só se aplica a convite e recuperação. */
public record PedidoAcesso(long contaId, long autorId, AcaoAcesso acao, String destino) {
    @Override
    public String toString() {
        return "PedidoAcesso[contaId=" + contaId + ", autorId=" + autorId + ", acao=" + acao + "]";
    }
}
