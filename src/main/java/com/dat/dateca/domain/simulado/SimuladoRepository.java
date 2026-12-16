package com.dat.dateca.domain.simulado;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SimuladoRepository extends JpaRepository<Simulado, UUID> {

    /** Só o dono enxerga o simulado: de outro aluno, a busca volta vazia (404). */
    Optional<Simulado> findByIdAndStudentId(UUID id, UUID studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Simulado s where s.id = :id")
    Optional<Simulado> travar(@Param("id") UUID id);

    List<Simulado> findByStudentIdOrderByCriadoEmDesc(UUID studentId, Pageable pagina);

    @Query("select s.id from Simulado s where s.finalizadoEm is null and s.prazo < :antesDe")
    List<UUID> idsVencidos(@Param("antesDe") Instant antesDe);
}
