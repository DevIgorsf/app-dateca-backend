package com.dat.dateca.acesso.domain;

import java.time.Instant;

/**
 * Benefícios de um plano concedidos a uma conta sem pagamento. LEGADO preserva o uso das contas anteriores aos
 * planos e não tem fim. MANUAL é a liberação feita pela administração, sempre com prazo.
 */
public record Concessao(long id, long conta, long plano, Tipo tipo, String motivo, Instant inicio, Instant fim,
                        Long autor, Instant revogadaEm, Long revogadaPor, String motivoRevogacao) {
    public enum Tipo { LEGADO, MANUAL }

    /** Fim exclusivo: no instante {@code fim} a concessão já não vale. */
    public boolean vigente(Instant agora) {
        return revogadaEm == null && !agora.isBefore(inicio) && (fim == null || agora.isBefore(fim));
    }

    public String situacao(Instant agora) {
        if (revogadaEm != null) return "REVOGADA";
        if (agora.isBefore(inicio)) return "AGENDADA";
        return vigente(agora) ? "VIGENTE" : "ENCERRADA";
    }
}
