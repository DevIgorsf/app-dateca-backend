package com.dat.dateca.questoes.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;

/** Cópia de questões do banco para um rascunho de prova. */
public interface BancoReutilizavel {
    /** Recusa a questão que não estiver no banco visível à conta. */
    void autorizar(ContaAutenticada conta, String questao);

    /** Conteúdo atual da questão. Não verifica acesso: chame {@link #autorizar} antes. */
    QuestaoReutilizavel obter(String questao);
}
