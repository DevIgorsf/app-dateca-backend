package com.dat.dateca.domain.desempenho;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DesempenhoQuestaoRepository extends JpaRepository<DesempenhoQuestao, UUID> {

    org.springframework.data.domain.Page<DesempenhoQuestao> findByFonteNot(FonteDesempenho fonte,
            org.springframework.data.domain.Pageable pagina);

    boolean existsByFonteAndReferenciaId(FonteDesempenho fonte, UUID referenciaId);

    List<DesempenhoQuestao> findByFonteAndReferenciaId(FonteDesempenho fonte, UUID referenciaId);

    /*
     * Os filtros de aluno e prova são opcionais: com "todos" = true a lista é ignorada, mas precisa ter ao menos
     * um elemento, porque "in ()" é inválido no MySQL. Quem monta a chamada é DesempenhoConsultaService.
     */
    String FILTRO = """
            where d.dia between :de and :ate
              and d.fonte in :fontes
              and (:todosAlunos = true or d.studentId in :alunos)
              and (:todasProvas = true or d.provaId in :provas)
              and (:disciplina is null or d.disciplina = :disciplina)
            """;

    @Query("select new com.dat.dateca.domain.desempenho.ContagemTopicoDia("
            + "d.topico, d.dia, count(d), sum(case when d.acertou = true then 1L else 0L end)) "
            + "from DesempenhoQuestao d " + FILTRO + " group by d.topico, d.dia")
    List<ContagemTopicoDia> contarPorTopicoEDia(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina);

    @Query("select new com.dat.dateca.domain.desempenho.ContagemAlunosTopico(d.topico, count(distinct d.studentId)) "
            + "from DesempenhoQuestao d " + FILTRO + " group by d.topico")
    List<ContagemAlunosTopico> contarAlunosPorTopico(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina);
}
