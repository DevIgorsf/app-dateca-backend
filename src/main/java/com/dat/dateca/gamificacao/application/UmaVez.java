package com.dat.dateca.gamificacao.application;

/** Roda uma tarefa uma única vez por chave, mesmo com várias instâncias da API. Se ela falhar, a chave fica livre. */
public interface UmaVez {
    /** @return verdadeiro se a tarefa rodou agora; falso se já tinha rodado */
    boolean executar(String chave, Runnable tarefa);
}
