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

    /** Candidatas ao aviso de abertura: publicadas e com abertura entre os dois dias. */
    List<Prova> findByPublicadaTrueAndDataAberturaBetween(java.time.LocalDate de, java.time.LocalDate ate);

    List<Prova> findAllByOrderByCriadaEmDesc();

    @Query("""
            select new com.dat.dateca.domain.prova.ProvaQuestaoResumoDTO(
                q.id, p.id, p.titulo, q.ordem, q.statement, p.dificuldade)
            from ProvaQuestao q join q.prova p
            order by p.criadaEm desc, p.id, q.ordem, q.id
            """)
    List<ProvaQuestaoResumoDTO> listarQuestoesAdmin();

    /** [id da questão, id da prova, título, ordem, enunciado, disciplina, dificuldade] para o banco de questões. */
    @Query("""
            select q.id, p.id, p.titulo, q.ordem, q.statement, p.disciplina, p.dificuldade
            from ProvaQuestao q join q.prova p
            order by p.criadaEm desc, p.id, q.ordem, q.id
            """)
    List<Object[]> listarQuestoesParaBanco();

    @Query("select p.id from Prova p where p.usuarioImportadorId = :usuarioId")
    List<UUID> idsImportadasPor(@org.springframework.data.repository.query.Param("usuarioId") Long usuarioId);

    @Query("""
            select new com.dat.dateca.domain.desempenho.ProvaFiltroDTO(p.id, p.titulo, p.disciplina)
            from Prova p where p.publicada = true order by p.criadaEm desc
            """)
    List<com.dat.dateca.domain.desempenho.ProvaFiltroDTO> listarParaFiltroDesempenho();

    @Query("""
            select new com.dat.dateca.domain.desempenho.ProvaFiltroDTO(p.id, p.titulo, p.disciplina)
            from Prova p where p.publicada = true and p.usuarioImportadorId = :usuarioId order by p.criadaEm desc
            """)
    List<com.dat.dateca.domain.desempenho.ProvaFiltroDTO> listarParaFiltroDesempenho(
            @org.springframework.data.repository.query.Param("usuarioId") Long usuarioId);
}
