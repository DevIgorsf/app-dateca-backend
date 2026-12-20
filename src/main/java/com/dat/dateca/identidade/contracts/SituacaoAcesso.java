package com.dat.dateca.identidade.contracts;

/** Estado administrativo de uma conta. A revisão muda a cada invalidação de sessões. */
public record SituacaoAcesso(long contaId, String login, Papel papel, boolean bloqueada, boolean convitePendente,
                             long revisao) {
    @Override
    public String toString() {
        return "SituacaoAcesso[contaId=" + contaId + ", papel=" + papel + ", revisao=" + revisao + "]";
    }
}
