package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProvaTentativaRepository extends JpaRepository<ProvaTentativa, UUID> {

    Optional<ProvaTentativa> findByProvaIdAndStudentId(UUID provaId, UUID studentId);

    /** Tentativas iniciadas que ainda ocupam vaga: as finalizadas já contam como submissão. */
    long countByProvaIdAndFinalizadaEmIsNull(UUID provaId);

    @Query("select t.id from ProvaTentativa t where t.finalizadaEm is null and t.prazo < :antesDe")
    List<UUID> idsVencidas(@Param("antesDe") Instant antesDe);

    /** Apaga uma a uma, para levar junto as respostas do rascunho. */
    void deleteByProvaId(UUID provaId);
}
