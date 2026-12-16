package com.dat.dateca.domain.desempenho;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Recorte das linhas de desempenho. {@code null} em {@code alunos} ou {@code provas} significa "sem filtro";
 * uma coleção vazia significa "nenhum" (o resultado é vazio).
 *
 * @param fontes quais respostas contam; as revisões ficam de fora da evolução para não inflar a taxa
 */
public record FiltroDesempenho(
        Collection<UUID> alunos,
        Collection<UUID> provas,
        String disciplina,
        Set<FonteDesempenho> fontes
) {

    public static final Set<FonteDesempenho> FONTES_EVOLUCAO =
            Set.of(FonteDesempenho.PROVA, FonteDesempenho.QUIZ, FonteDesempenho.SIMULADO);

    public static FiltroDesempenho doAluno(UUID studentId) {
        return new FiltroDesempenho(Set.of(studentId), null, null, FONTES_EVOLUCAO);
    }

    public static FiltroDesempenho daTurma(Collection<UUID> provas, String disciplina) {
        String limpa = disciplina == null || disciplina.isBlank() ? null : disciplina.strip();
        return new FiltroDesempenho(null, provas, limpa, FONTES_EVOLUCAO);
    }

    boolean vazio() {
        return (alunos != null && alunos.isEmpty()) || (provas != null && provas.isEmpty()) || fontes.isEmpty();
    }
}
