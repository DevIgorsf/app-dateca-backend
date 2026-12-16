package com.dat.dateca.domain.caderno;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Caderno de erros agrupado por tópico.
 *
 * @param dominadas questões que saíram do caderno depois de {@link Leitner#ACERTOS_PARA_SAIR} acertos seguidos
 */
public record CadernoDTO(long ativos, long paraHoje, long dominadas, List<Topico> topicos) {

    /** @param porCaixa quantidade em cada caixa, da 1 à 4 */
    public record Topico(String topico, long total, long paraHoje, List<Long> porCaixa, List<Item> itens) {
    }

    /** @param enunciado início do enunciado, para reconhecer a questão */
    public record Item(UUID id, String enunciado, String origem, int caixa, int acertosSeguidos,
                       LocalDate proximaRevisao, int erros) {
    }
}
