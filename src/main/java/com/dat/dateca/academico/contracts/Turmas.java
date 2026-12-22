package com.dat.dateca.academico.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface Turmas {
    /**
     * Turma do docente, bloqueada até o fim da transação em curso, que é obrigatória. Uma turma de outro docente é
     * recusada como se não existisse.
     */
    TurmaDocente reservar(ContaAutenticada conta, UUID turma);

    /** Como {@link #reservar}, recusando turma arquivada. */
    TurmaDocente reservarAtiva(ContaAutenticada conta, UUID turma);

    /** Alunos com matrícula ativa, em ordem de nome. */
    List<AlunoDaTurma> matriculados(UUID turma);

    /** Entradas e saídas, das mais recentes para as mais antigas. */
    List<MovimentoDaTurma> movimentos(UUID turma);

    /** Turmas em que o aluno tem matrícula ativa, em ordem de nome e sem o convite. */
    List<TurmaDocente> doAluno(UUID aluno);

    Map<UUID, String> nomes(Collection<UUID> turmas);

    /** Turma da instituição, com o nome do professor dono. */
    record DaInstituicao(TurmaDocente turma, String professor) {
    }

    /** Turmas da instituição, sem o convite, para relatórios da gestão. Não confere quem pede. */
    List<DaInstituicao> turmasDaInstituicao(long instituicao);

    /** Encerra as matrículas do aluno da conta nas turmas da instituição, quando ele deixa a vaga. */
    void encerrarMatriculasNaInstituicao(long instituicao, long contaAluno, long autor);
}
