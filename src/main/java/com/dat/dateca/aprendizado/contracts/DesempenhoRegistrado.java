package com.dat.dateca.aprendizado.contracts;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Respostas novas no histórico de estudo. Publicado na transação que as gravou, depois de o caderno de erros ter
 * sido atualizado.
 */
public record DesempenhoRegistrado(List<Resposta> respostas) {
    /** @param revisao resposta dada numa revisão do caderno, que não conta no ranking semanal */
    public record Resposta(UUID id, UUID aluno, LocalDate dia, boolean acertou, boolean respondida, boolean revisao) {
    }
}
