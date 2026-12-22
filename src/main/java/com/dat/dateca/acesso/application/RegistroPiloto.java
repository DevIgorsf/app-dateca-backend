package com.dat.dateca.acesso.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Participantes do piloto, uso deles e a pesquisa de disposição a pagar. */
public interface RegistroPiloto {
    /** Contas com liberação manual vigente de um plano marcado como piloto. Uma linha por liberação. */
    List<Participacao> participacoes(Instant agora);

    /** Uso da conta a partir do dia {@code desde}, no fuso dos alunos. */
    Uso uso(long usuario, LocalDate desde, LocalDate ultimaSemana);

    List<Faixa> faixas();

    /** Recusa, com conflito, se alguém já respondeu. */
    void substituirFaixas(List<String> rotulos);

    Optional<Resposta> resposta(long usuario);

    List<Resposta> respostas();

    /** @return falso se a conta já respondeu */
    boolean responder(long usuario, long plano, Long faixa, String comentario);

    record Participacao(long usuario, long plano, String nomePlano, Instant inicio, Instant fim) {}

    record Uso(long diasAtivos, boolean ativoNaSemana, long questoes, long simulados, long relatos, LocalDate ultimoDia) {}

    record Faixa(long id, int ordem, String rotulo) {}

    record Resposta(long usuario, Long faixa, String rotulo, String comentario, Instant respondidaEm) {}
}
