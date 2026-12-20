package com.dat.dateca.auditoria.contracts;

/** Ação administrativa confirmada. Não incluir senha, link de acesso ou dados financeiros. */
public record EventoSuporte(long alvo, long autor, String acao, String motivo, String anterior, String posterior,
                            String correlacao) {}
