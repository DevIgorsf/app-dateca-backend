package com.dat.dateca.questoes.contracts;

import java.util.Map;

/** Quantidade de conteúdo oficial em cada segmento. Avaliações responde, porque guarda as provas. */
public interface ConteudoDeSegmentos {
    record Conteudo(long provas, long questoes) {
        public static final Conteudo VAZIO = new Conteudo(0, 0);
    }

    /** Segmento sem prova oficial fica fora do mapa. */
    Map<Long, Conteudo> porSegmento();
}
