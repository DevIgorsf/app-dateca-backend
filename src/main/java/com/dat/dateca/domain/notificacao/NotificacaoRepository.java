package com.dat.dateca.domain.notificacao;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {

    List<Notificacao> findByDestinatarioIdOrderByCriadaEmDescIdDesc(UUID destinatarioId, Pageable pageable);

    long countByDestinatarioIdAndLidaEmIsNull(UUID destinatarioId);

    long countByDestinatarioIdAndChaveDedup(UUID destinatarioId, String chaveDedup);

    /** Só marca notificações do próprio destinatário: o id de outro aluno não altera nada. */
    @Modifying
    @Query("update Notificacao n set n.lidaEm = :agora "
            + "where n.id = :id and n.destinatarioId = :destinatario and n.lidaEm is null")
    int marcarLida(@Param("id") Long id, @Param("destinatario") UUID destinatario, @Param("agora") Instant agora);

    @Modifying
    @Query("update Notificacao n set n.lidaEm = :agora where n.destinatarioId = :destinatario and n.lidaEm is null")
    int marcarTodasLidas(@Param("destinatario") UUID destinatario, @Param("agora") Instant agora);
}
