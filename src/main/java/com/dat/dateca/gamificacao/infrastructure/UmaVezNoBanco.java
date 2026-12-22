package com.dat.dateca.gamificacao.infrastructure;

import com.dat.dateca.gamificacao.application.UmaVez;
import com.dat.dateca.infra.job.ExecucaoUnica;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Chave em job_executado, na mesma transação da tarefa. */
@Component
@RequiredArgsConstructor
class UmaVezNoBanco implements UmaVez {
    private final ExecucaoUnica execucao;

    @Override
    public boolean executar(String chave, Runnable tarefa) {
        return execucao.executar(chave, tarefa);
    }
}
