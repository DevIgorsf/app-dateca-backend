package com.dat.dateca.domain.prova;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ProvaRepository extends JpaRepository<Prova, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Prova> findLockedById(UUID id);

    @Query("select distinct p.id from Prova p join p.questoes q where q.origem.exam.id = :examId and p.embaralharAlternativas is null")
    List<UUID> atividadesDoExame(@org.springframework.data.repository.query.Param("examId") UUID examId);

    List<Prova> findByCriadorIdOrderByCriadaEmDesc(UUID criadorId);

    /** Provas montadas ou importadas pela conta do painel, das mais recentes para as mais antigas. */
    List<Prova> findByUsuarioImportadorIdOrderByCriadaEmDesc(Long usuarioId);

    @Query("""
            select p from Prova p where p.publicada = true and (
                (p.proximaVersaoId is null and (p.oficial = false or p.segmentoId in :segmentos))
                or exists (select t.id from ProvaTentativa t where t.provaId = p.id and t.studentId = :aluno)
                or exists (select s.id from ProvaSubmissao s where s.prova = p and s.studentId = :aluno)
            ) order by p.criadaEm desc
            """)
    List<Prova> publicasPara(UUID aluno, java.util.Collection<Long> segmentos);

    /** Candidatas ao aviso de abertura: publicadas e com abertura entre os dois dias. */
    List<Prova> findByPublicadaTrueAndDataAberturaBetween(java.time.LocalDate de, java.time.LocalDate ate);

    List<Prova> findAllByOrderByCriadaEmDesc();

    @Query("select p.id from Prova p where p.usuarioImportadorId = :usuarioId")
    List<UUID> idsImportadasPor(@org.springframework.data.repository.query.Param("usuarioId") Long usuarioId);

    @Query("""
            select new com.dat.dateca.avaliacoes.contracts.ProvaPublicada(p.id, p.titulo, p.disciplina)
            from Prova p where p.publicada = true order by p.criadaEm desc
            """)
    List<com.dat.dateca.avaliacoes.contracts.ProvaPublicada> listarPublicadas();

    @Query("""
            select new com.dat.dateca.avaliacoes.contracts.ProvaPublicada(p.id, p.titulo, p.disciplina)
            from Prova p where p.publicada = true and p.usuarioImportadorId = :usuarioId order by p.criadaEm desc
            """)
    List<com.dat.dateca.avaliacoes.contracts.ProvaPublicada> listarPublicadas(
            @org.springframework.data.repository.query.Param("usuarioId") Long usuarioId);
}
