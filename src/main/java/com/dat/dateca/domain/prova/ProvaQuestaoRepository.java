package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProvaQuestaoRepository extends JpaRepository<ProvaQuestao, UUID> {
    String DISPONIVEIS = """
            from ProvaQuestao q join q.prova p
            where p.publicada = true and p.visibilidade = 'TODOS'
              and (p.dataAbertura is null or p.dataAbertura < :hoje
                   or (p.dataAbertura = :hoje and (p.horaAbertura is null or p.horaAbertura <= :hora)))
              and (p.dataEncerramento is null or p.dataEncerramento >= :hoje)
              and q.correctAnswer is not null and q.statement is not null and q.statement <> ''
            """;

    @Query("select q.id " + DISPONIVEIS)
    List<UUID> idsParaQuiz(LocalDate hoje, LocalTime hora);

    @Query("select q " + DISPONIVEIS + " and q.id = :id")
    Optional<ProvaQuestao> buscarParaQuiz(UUID id, LocalDate hoje, LocalTime hora);
}
