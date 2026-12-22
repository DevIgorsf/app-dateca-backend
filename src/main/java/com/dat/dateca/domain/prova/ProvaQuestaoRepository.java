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

    /** Só o banco oficial, nos segmentos liberados aos usuários. */
    String OFICIAL = "p.oficial = true and p.segmentoId in :segmentos and p.publicada = true and p.visibilidade = 'TODOS'";

    String DISPONIVEIS = """
            from ProvaQuestao q join q.prova p
            where\s""" + OFICIAL + """
              and p.gabaritoAoFinal = false and p.duracaoMinutos is null
              and (p.dataAbertura is null or p.dataAbertura < :hoje
                   or (p.dataAbertura = :hoje and (p.horaAbertura is null or p.horaAbertura <= :hora)))
              and (p.dataEncerramento is null or p.dataEncerramento >= :hoje)
              and q.correctAnswer is not null and q.statement is not null and q.statement <> ''
            """;

    @Query("select q.id " + DISPONIVEIS + " and p.proximaVersaoId is null")
    List<UUID> idsParaQuiz(LocalDate hoje, LocalTime hora, Collection<Long> segmentos);

    /** Questões, entre as informadas, cujo enunciado contém o padrão. A comparação ignora maiúsculas e acentos. */
    @Query("select q.id from ProvaQuestao q where q.id in :ids and q.statement like :padrao escape '!'")
    java.util.Set<UUID> comTexto(Collection<UUID> ids, String padrao);

    @Query("select q " + DISPONIVEIS + " and q.id = :id")
    Optional<ProvaQuestao> buscarParaQuiz(UUID id, LocalDate hoje, LocalTime hora, Collection<Long> segmentos);
}
