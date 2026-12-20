package com.dat.dateca.identidade.contracts;

/** Resultado de uma ação. O efeito descreve envios realizados, sem conter o link ou o destino. */
public record Transicao(SituacaoAcesso anterior, SituacaoAcesso posterior, String efeito) {}
