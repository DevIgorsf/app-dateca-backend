package com.dat.dateca.identidade.contracts;

/**
 * Autor da requisição, para os módulos fora da Identidade. Um controller o recebe como parâmetro; o valor é nulo
 * quando a requisição não está autenticada.
 */
public record ContaAutenticada(long contaId, Papel papel) {}
