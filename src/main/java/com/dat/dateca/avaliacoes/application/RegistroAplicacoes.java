package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.ConvocacoesDoAluno;
import com.dat.dateca.domain.prova.Prova;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Provas aplicadas às turmas e os alunos convocados para cada uma. */
public interface RegistroAplicacoes extends ConvocacoesDoAluno {
    record Convocado(UUID aluno, LocalDateTime inclusao, long responsavel, String situacao) {
    }

    record ProvaDoAluno(UUID prova, UUID turma, String titulo, LocalDate abertura, LocalDate encerramento,
                        Integer minutos, boolean gabaritoAoFinal, String situacao) {
    }

    record Lembrete(UUID aluno, UUID prova, String titulo) {
    }

    /** Alternativa marcada, na letra original, numa entrega. */
    record Marcacao(UUID aluno, UUID questao, char alternativa) {
    }

    void aplicar(UUID prova, UUID turma);

    boolean aplicada(UUID prova, UUID turma);

    /** Provas da turma, das publicadas mais recentemente para as mais antigas. */
    List<UUID> daTurma(UUID turma);

    Optional<Prova> prova(UUID id);

    /** Bloqueia a prova até o fim da transação em curso. */
    Optional<Prova> travarProva(UUID id);

    void convocar(UUID prova, UUID aluno, long autor);

    /** Inclui quem foi dispensado depois. */
    boolean convocado(UUID prova, UUID aluno);

    /** @return falso se o aluno já tiver começado a prova, estiver dispensado ou não estiver convocado */
    boolean dispensar(UUID prova, UUID aluno, long autor);

    /** Todos os convocados, com a situação calculada no dia informado. */
    List<Convocado> convocados(UUID prova, LocalDate hoje);

    /** Alunos convocados e não dispensados. */
    List<UUID> destinatarios(UUID prova);

    /** Contas dos professores das turmas em que a prova foi aplicada. */
    List<Long> docentes(UUID prova);

    /** Acertos de cada aluno que entregou a prova. */
    java.util.Map<UUID, Integer> acertos(UUID prova);

    /** Alternativas marcadas nas entregas da prova, sem as questões em branco. */
    List<Marcacao> marcacoes(UUID prova);

    List<ProvaDoAluno> doAluno(UUID aluno, LocalDate hoje);

    /** Convocados que ainda não entregaram uma prova que encerra no dia informado. */
    List<Lembrete> pendentesNoUltimoDia(LocalDate hoje);
}
