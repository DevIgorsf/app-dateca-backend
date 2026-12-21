package com.dat.dateca.academico.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.MovimentoDaTurma;
import com.dat.dateca.academico.contracts.TurmaDocente;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Persistência das turmas e matrículas. As operações {@code travar} bloqueiam a linha até o fim da transação. */
public interface RegistroTurmas {
    Optional<TurmaDocente> travarDoDocente(UUID turma, long conta);

    /** Turma ativa cujo convite ainda vale no dia informado. */
    Optional<TurmaDocente> travarPeloConvite(UUID convite, LocalDate hoje);

    void travar(UUID turma);

    List<TurmaDocente> doDocente(long conta);

    void criar(UUID turma, long conta, String nome, String disciplina, String periodo);

    /** Também revoga o convite. */
    void arquivar(UUID turma, boolean arquivada);

    /** Convite e validade nulos revogam o anterior. */
    void convidar(UUID turma, UUID convite, LocalDate validade);

    /** Situação da matrícula, bloqueada. Vazio se o aluno nunca entrou na turma. */
    Optional<Boolean> travarMatricula(UUID turma, UUID aluno);

    void matricular(UUID turma, UUID aluno, long autor, boolean entrada);

    List<AlunoDaTurma> matriculados(UUID turma);

    List<MovimentoDaTurma> movimentos(UUID turma);

    List<TurmaDocente> doAluno(UUID aluno);

    Map<UUID, String> nomes(Collection<UUID> turmas);
}
