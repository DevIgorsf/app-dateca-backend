package com.dat.dateca.infra.job;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;

/**
 * Roda uma tarefa uma única vez, mesmo com várias instâncias da aplicação. A tarefa e o registro em
 * {@code job_executado} ficam na mesma transação: se a tarefa falhar, o registro é desfeito e ela roda de
 * novo na próxima subida. Uma segunda instância espera o lock da chave primária e desiste ao ver a duplicata.
 */
@Component
@RequiredArgsConstructor
public class ExecucaoUnica {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transacao;
    private final Clock clock;

    /** @return {@code true} se a tarefa rodou agora; {@code false} se já tinha rodado antes. */
    public boolean executar(String nome, Runnable tarefa) {
        return Boolean.TRUE.equals(transacao.execute(status -> {
            try {
                jdbc.update("INSERT INTO job_executado (nome, executado_em) VALUES (?, ?)",
                        nome, Timestamp.from(clock.instant()));
            } catch (DuplicateKeyException jaExecutado) {
                return false;
            }
            tarefa.run();
            return true;
        }));
    }
}
