package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProvaSubmissaoRepository extends JpaRepository<ProvaSubmissao, UUID> {

    long countByProva_Id(UUID provaId);

    boolean existsByProva_IdAndStudentId(UUID provaId, UUID studentId);

    @EntityGraph(attributePaths = "respostas")
    Optional<ProvaSubmissao> findByProva_IdAndStudentId(UUID provaId, UUID studentId);

    List<ProvaSubmissao> findByProva_IdOrderByAcertosDescRespondidoEmAsc(UUID provaId);

    /** Traz as respostas na mesma consulta: o relatório lê todas. */
    @EntityGraph(attributePaths = "respostas")
    List<ProvaSubmissao> findWithRespostasByProva_Id(UUID provaId);

    @org.springframework.data.jpa.repository.Query("select s.id from ProvaSubmissao s where s.id > :cursor order by s.id")
    List<UUID> idsDepoisDe(@org.springframework.data.repository.query.Param("cursor") UUID cursor,
                           org.springframework.data.domain.Limit limite);
}
