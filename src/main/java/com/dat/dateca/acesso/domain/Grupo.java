package com.dat.dateca.acesso.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Grupo de um plano em grupo: o titular, que recebeu a liberação, e quem entrou pelo código dele. Os membros têm os
 * benefícios dos planos em grupo do titular enquanto a liberação dele vale. Uma conta é titular ou membro, nunca os dois.
 */
public record Grupo(long titular, String codigo, List<Membro> membros) {
    /** Pessoas no grupo, contando o titular. */
    public static final int PESSOAS = 5;
    public static final int TAMANHO_DO_CODIGO = 8;
    /** Sem 0, O, 1, I e L, para o código ser lido e ditado sem engano. */
    private static final String LETRAS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    public record Membro(long conta, Instant entrouEm) {}

    public Grupo {
        if (!valido(codigo)) throw new IllegalArgumentException("Código de grupo inválido.");
        membros = List.copyOf(membros);
        if (membros.size() > PESSOAS - 1) throw new IllegalArgumentException("O grupo passou do tamanho máximo.");
    }

    public static String novoCodigo(RandomGenerator sorteio) {
        var codigo = new StringBuilder(TAMANHO_DO_CODIGO);
        for (int i = 0; i < TAMANHO_DO_CODIGO; i++) codigo.append(LETRAS.charAt(sorteio.nextInt(LETRAS.length())));
        return codigo.toString();
    }

    /** O código como o aluno digitou: sem espaços nem hífens e em maiúsculas. Vazio se não pode ser um código. */
    public static Optional<String> normalizar(String digitado) {
        if (digitado == null) return Optional.empty();
        String codigo = digitado.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        return valido(codigo) ? Optional.of(codigo) : Optional.empty();
    }

    private static boolean valido(String codigo) {
        return codigo != null && codigo.length() == TAMANHO_DO_CODIGO && codigo.chars().allMatch(c -> LETRAS.indexOf(c) >= 0);
    }

    public int pessoas() {
        return membros.size() + 1;
    }

    public boolean cheio() {
        return pessoas() >= PESSOAS;
    }

    public boolean temMembro(long conta) {
        return membros.stream().anyMatch(m -> m.conta() == conta);
    }

    public Grupo admitir(long conta, Instant agora) {
        if (conta == titular) throw new ConflitoDeAcesso("Este é o seu próprio grupo. Compartilhe o código com os colegas.");
        if (temMembro(conta)) throw new ConflitoDeAcesso("Você já faz parte deste grupo.");
        if (cheio()) throw new ConflitoDeAcesso("O grupo já tem " + PESSOAS + " pessoas. Peça ao titular para liberar uma vaga.");
        var novos = new ArrayList<>(membros);
        novos.add(new Membro(conta, agora));
        return new Grupo(titular, codigo, novos);
    }

    public Grupo remover(long conta) {
        if (!temMembro(conta)) throw new ConflitoDeAcesso("Essa pessoa não faz parte do grupo. Atualize a página.");
        return new Grupo(titular, codigo, membros.stream().filter(m -> m.conta() != conta).toList());
    }

    public Grupo comCodigo(String novo) {
        return new Grupo(titular, novo, membros);
    }
}
