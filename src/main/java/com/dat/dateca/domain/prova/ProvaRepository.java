package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ProvaRepository extends JpaRepository<Prova, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Prova> findLockedById(UUID id);

    List<Prova> findByCriadorIdOrderByCriadaEmDesc(UUID criadorId);

    List<Prova> findByPublicadaTrueOrderByCriadaEmDesc();

    List<Prova> findAllByOrderByCriadaEmDesc();

    @Query("""
            select new com.dat.dateca.domain.prova.ProvaQuestaoResumoDTO(
                q.id, p.id, p.titulo, q.ordem, q.statement, p.dificuldade)
            from ProvaQuestao q join q.prova p
            order by p.criadaEm desc, p.id, q.ordem, q.id
            """)
    List<ProvaQuestaoResumoDTO> listarQuestoesAdmin();
}
