package com.dat.dateca.avaliacoes.contracts;

import java.time.LocalDate;
import java.util.UUID;

/** Leva a correção de uma entrega ao desempenho e ao caderno do aluno. Implementada por Aprendizado. */
public interface CorrecaoDeDesempenho {
    /**
     * Exige transação em curso.
     *
     * @param visivelAPartir dia em que o erro pode aparecer ao aluno; nulo se já puder
     * @return falso se a entrega não tiver desempenho registrado para a questão
     */
    boolean corrigir(UUID submissao, UUID questao, boolean acertou, LocalDate visivelAPartir);
}
