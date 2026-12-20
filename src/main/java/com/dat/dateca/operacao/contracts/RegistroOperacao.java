package com.dat.dateca.operacao.contracts;

import java.util.UUID;

/** Sinais técnicos enviados por outros módulos à Operação. */
public interface RegistroOperacao {
    void api(String rota, int status, UUID operacao, UUID requisicao, long ms);

    /** Batimento de uma tarefa agendada, usado pelas sondas. */
    void tarefaConcluida();
}
