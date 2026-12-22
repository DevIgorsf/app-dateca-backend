package com.dat.dateca.instituicoes.domain;

import java.time.Instant;

/** Cliente institucional. Contrata vagas de professor e de aluno por meio de contratos. */
public record Instituicao(long id, String nome, String documento, Situacao situacao, Instant criadaEm) {
    public enum Situacao { ATIVA, INATIVA }

    public static final int NOME_MAXIMO = 120;

    public Instituicao {
        nome = nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
        if (nome.isEmpty() || nome.length() > NOME_MAXIMO)
            throw new ConflitoInstitucional("Informe o nome da instituição, com até " + NOME_MAXIMO + " caracteres.");
        documento = documento(documento);
    }

    public static Instituicao nova(String nome, String documento) {
        return new Instituicao(0, nome, documento, Situacao.ATIVA, null);
    }

    public Instituicao editar(String nome, String documento, Situacao situacao) {
        return new Instituicao(id, nome, documento, situacao == null ? this.situacao : situacao, criadaEm);
    }

    public String resumo() {
        return nome + (documento == null ? "" : " · CNPJ " + cnpj(documento)) + " · " + (situacao == Situacao.ATIVA ? "ativa" : "inativa");
    }

    private static String cnpj(String d) {
        return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12) + "-" + d.substring(12);
    }

    /** CNPJ opcional: só os dígitos, conferidos pelos dígitos verificadores. */
    static String documento(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String d = valor.replaceAll("[.\\-/\\s]", "");
        if (!d.matches("\\d{14}") || d.chars().distinct().count() == 1 || !verificadores(d))
            throw new ConflitoInstitucional("CNPJ inválido. Confira os 14 dígitos ou deixe o campo vazio.");
        return d;
    }

    private static boolean verificadores(String d) {
        return digito(d, 12) == d.charAt(12) - '0' && digito(d, 13) == d.charAt(13) - '0';
    }

    private static int digito(String d, int n) {
        int soma = 0;
        for (int i = 0; i < n; i++) soma += (d.charAt(i) - '0') * ((n - i - 1) % 8 + 2);
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
