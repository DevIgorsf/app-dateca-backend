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

    /** Qualquer turma, para o gestor da instituição dona dela. */
    Optional<TurmaDocente> travarPorId(UUID turma);

    void travar(UUID turma);

    /** Conta do professor dono da turma. */
    Optional<Long> docente(UUID turma);

    List<TurmaDocente> doDocente(long conta);

    /** {@code instituicao} nula na turma do próprio professor. */
    void criar(UUID turma, long conta, String nome, String disciplina, String periodo, Long instituicao);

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

    /** Turmas da instituição, ativas primeiro, com o docente e quantos alunos estão matriculados. */
    List<DaInstituicao> daInstituicao(long instituicao);

    /** Matrículas ativas do aluno da conta nas turmas da instituição, bloqueadas. */
    List<Matricula> matriculasNaInstituicao(long instituicao, long contaAluno);

    Map<UUID, String> nomes(Collection<UUID> turmas);

    record DaInstituicao(TurmaDocente turma, long docente, int alunos) {}

    record Matricula(UUID turma, UUID aluno) {}
}
