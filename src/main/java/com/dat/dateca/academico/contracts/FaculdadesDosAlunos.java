package com.dat.dateca.academico.contracts;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** A faculdade que cada aluno informou no perfil, para o placar das faculdades. */
public interface FaculdadesDosAlunos {
    record Identificacao(long id, String nome, String sigla, String uf) {
    }

    /** {@code aprovada} é falso enquanto a sugestão do aluno espera a administração. */
    record DoAluno(Identificacao faculdade, boolean aprovada) {
    }

    /** Faculdades aprovadas do catálogo, pelo id. */
    Map<Long, Identificacao> aprovadas();

    /** Alunos que escolheram uma faculdade aprovada, com o id dela. */
    Map<UUID, Long> alunosDasAprovadas();

    Optional<DoAluno> doAluno(UUID aluno);
}
