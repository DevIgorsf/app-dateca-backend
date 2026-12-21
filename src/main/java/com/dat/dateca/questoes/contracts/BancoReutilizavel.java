package com.dat.dateca.questoes.contracts;

import java.util.Collection;
import com.dat.dateca.identidade.contracts.ContaAutenticada;

/** Cópia de questões do banco para um rascunho de prova. */
public interface BancoReutilizavel {
    /** Recusa se alguma questão estiver fora do banco visível à conta. */
    void autorizar(ContaAutenticada conta, Collection<String> questoes);

    /** Conteúdo atual da questão. Não verifica acesso: chame {@link #autorizar} antes. */
    QuestaoReutilizavel obter(String questao);
}
