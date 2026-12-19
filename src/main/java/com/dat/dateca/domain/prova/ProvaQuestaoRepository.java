package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProvaQuestaoRepository extends JpaRepository<ProvaQuestao, UUID> {

    /** Outra cópia da mesma questão importada, para quando a prova original foi editada ou excluída. */
    Optional<ProvaQuestao> findFirstByOrigem_Id(UUID origemId);
    String DISPONIVEIS = """
            from ProvaQuestao q join q.prova p
            where p.publicada = true and p.visibilidade = 'TODOS'
              and p.gabaritoAoFinal = false and p.duracaoMinutos is null
              and (p.dataAbertura is null or p.dataAbertura < :hoje
                   or (p.dataAbertura = :hoje and (p.horaAbertura is null or p.horaAbertura <= :hora)))
              and (p.dataEncerramento is null or p.dataEncerramento >= :hoje)
              and q.correctAnswer is not null and q.statement is not null and q.statement <> ''
            """;

    /**
     * Questões que o aluno pode treinar em simulado: provas publicadas que ele pode ver e cujo gabarito ele já pode
     * conhecer (encerradas, ou já respondidas fora do modo prova).
     */
    @Query("""
            select q from ProvaQuestao q join fetch q.prova p left join fetch q.origem
            where p.publicada = true and p.proximaVersaoId is null and p.visibilidade <> 'TURMA'
              and q.correctAnswer is not null and q.statement is not null and q.statement <> ''
              and (p.visibilidade <> 'AMIGOS' or p.criadorId = :aluno or p.criadorId in :amigos)
              and (p.dataEncerramento < :hoje
                   or (p.gabaritoAoFinal = false and exists (
                        select 1 from ProvaSubmissao s where s.prova = p and s.studentId = :aluno)))
            """)
    List<ProvaQuestao> poolParaSimulado(UUID aluno, Collection<UUID> amigos, LocalDate hoje);

    @Query("select q.id " + DISPONIVEIS + " and p.proximaVersaoId is null")
    List<UUID> idsParaQuiz(LocalDate hoje, LocalTime hora);

    @Query("select q " + DISPONIVEIS + " and q.id = :id")
    Optional<ProvaQuestao> buscarParaQuiz(UUID id, LocalDate hoje, LocalTime hora);
}
