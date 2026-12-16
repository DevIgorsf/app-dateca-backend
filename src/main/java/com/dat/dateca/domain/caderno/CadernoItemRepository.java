package com.dat.dateca.domain.caderno;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CadernoItemRepository extends JpaRepository<CadernoItem, UUID> {

    Optional<CadernoItem> findByStudentIdAndChaveQuestao(UUID studentId, UUID chaveQuestao);

    /** Só o dono: de outro aluno, a busca volta vazia (404). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CadernoItem c where c.id = :id and c.studentId = :aluno")
    Optional<CadernoItem> travarDoAluno(@Param("id") UUID id, @Param("aluno") UUID aluno);

    String PARA_REVISAR = """
            from CadernoItem c
            where c.studentId = :aluno and c.concluidoEm is null and c.proximaRevisao <= :hoje
              and (c.visivelAPartir is null or c.visivelAPartir <= :hoje)
            """;

    @Query("select c " + PARA_REVISAR + " order by c.proximaRevisao, c.caixa, c.adicionadoEm")
    List<CadernoItem> paraRevisar(@Param("aluno") UUID aluno, @Param("hoje") LocalDate hoje);

    @Query("select count(c) " + PARA_REVISAR)
    long contarParaRevisar(@Param("aluno") UUID aluno, @Param("hoje") LocalDate hoje);

    @Query("""
            select c from CadernoItem c
            where c.studentId = :aluno and c.concluidoEm is null
              and (c.visivelAPartir is null or c.visivelAPartir <= :hoje)
              and (:topico is null or c.topico = :topico)
            order by c.topico, c.proximaRevisao
            """)
    List<CadernoItem> ativos(@Param("aluno") UUID aluno, @Param("hoje") LocalDate hoje, @Param("topico") String topico);

    long countByStudentIdAndConcluidoEmIsNotNull(UUID studentId);
}
