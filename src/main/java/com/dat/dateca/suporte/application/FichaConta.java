package com.dat.dateca.suporte.application;

import com.dat.dateca.identidade.contracts.Papel;

import java.time.Instant;
import java.util.List;

/** Respostas da API de Contas e suporte. Os nomes dos campos fazem parte do contrato com o painel. */
public final class FichaConta {
    private FichaConta() {}

    public enum Situacao { ATIVA, BLOQUEADA, PENDENTE }

    public record Conta(long id, Papel perfil, String matricula, String email, Situacao situacao,
                        boolean vinculo, boolean convite, long revisao) {}

    public record Evento(long autor, String acao, String motivo, String anterior, String posterior,
                         Instant data, String correlacao) {}

    public record Ficha(Conta conta, String restricao, List<Evento> historico) {}
}
