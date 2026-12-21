package com.dat.dateca.academico.contracts;

import java.util.Collection;
import java.util.UUID;

/** Pontos acumulados pelo aluno no quiz. */
public interface PontuacaoDeAlunos {
    /** Exige transação em curso. */
    void creditar(UUID aluno, int pontos);

    /** Alunos em ordem de pontos. Em empate, vem antes a menor matrícula. */
    PerfisDeAlunos.Pagina ranking(Collection<UUID> alunos, int pagina, int tamanho);

    /** Posição do aluno entre os informados, a partir de 1, na mesma ordem do ranking. */
    int posicao(PerfilAluno aluno, Collection<UUID> alunos);
}
