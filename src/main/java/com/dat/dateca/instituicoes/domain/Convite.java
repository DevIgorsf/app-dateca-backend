package com.dat.dateca.instituicoes.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

/** Convite por e-mail para participar de uma instituição. Vale por {@link #PRAZO}. */
public record Convite(long id, long instituicao, PapelNaInstituicao papel, String email, Instant criadoEm, Instant expiraEm,
                      Situacao situacao, Instant respondidoEm) {
    public static final Duration PRAZO = Duration.ofDays(7);
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]{1,64}@[^@\\s.]+(\\.[^@\\s.]+)+");

    /** Situação gravada. Vencido não é gravado: é um PENDENTE fora do prazo. */
    public enum Situacao { PENDENTE, ACEITO, RECUSADO, CANCELADO }

    /** Situação mostrada, com o vencimento calculado. */
    public enum Estado { PENDENTE, VENCIDO, ACEITO, RECUSADO, CANCELADO }

    public static String email(String informado) {
        String email = informado == null ? "" : informado.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) throw new ConflitoInstitucional("Informe um e-mail válido.");
        return email;
    }

    public boolean reserva(Instant agora) {
        return estado(agora) == Estado.PENDENTE;
    }

    public Estado estado(Instant agora) {
        return switch (situacao) {
            case PENDENTE -> agora.isBefore(expiraEm) ? Estado.PENDENTE : Estado.VENCIDO;
            case ACEITO -> Estado.ACEITO;
            case RECUSADO -> Estado.RECUSADO;
            case CANCELADO -> Estado.CANCELADO;
        };
    }

    public String resumo() {
        return email + " como " + papel.rotulo();
    }
}
