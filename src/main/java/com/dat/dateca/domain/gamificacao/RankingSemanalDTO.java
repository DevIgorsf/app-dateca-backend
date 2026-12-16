package com.dat.dateca.domain.gamificacao;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Acertos do aluno e dos amigos na semana atual (segunda a domingo, em Brasília). Revisões do caderno e provas em
 * modo prova ainda não encerradas ficam de fora.
 */
public record RankingSemanalDTO(LocalDate semanaInicio, LocalDate semanaFim, List<Linha> linhas) {

    /** @param voce a linha do próprio aluno */
    public record Linha(int posicao, UUID studentId, String nome, long acertos, long respondidas, boolean voce) {
    }
}
