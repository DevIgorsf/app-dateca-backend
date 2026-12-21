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

    /** Resposta de prova em modo prova que ainda não encerrou (o gabarito não saiu). Usa {@code :hoje}. */
    String MODO_PROVA_ABERTO = "select 1 from Prova p where p.id = d.provaId and p.gabaritoAoFinal = true "
            + "and (p.dataEncerramento is null or p.dataEncerramento >= :hoje)";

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
            """ + " and (:ocultarModoProvaAberto = false or not exists (" + MODO_PROVA_ABERTO + ")) ";

    @Query("select new com.dat.dateca.domain.desempenho.ContagemTopicoDia("
            + "d.topico, d.dia, count(d), sum(case when d.acertou = true then 1L else 0L end)) "
            + "from DesempenhoQuestao d " + FILTRO + " group by d.topico, d.dia")
    List<ContagemTopicoDia> contarPorTopicoEDia(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina,
            @Param("ocultarModoProvaAberto") boolean ocultarModoProvaAberto, @Param("hoje") LocalDate hoje);

    @Query("select new com.dat.dateca.domain.desempenho.ContagemAlunosTopico(d.topico, count(distinct d.studentId)) "
            + "from DesempenhoQuestao d " + FILTRO + " group by d.topico")
    List<ContagemAlunosTopico> contarAlunosPorTopico(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina,
            @Param("ocultarModoProvaAberto") boolean ocultarModoProvaAberto, @Param("hoje") LocalDate hoje);

    String FILTRO_ATUAL = """
            where d.dia between :de and :ate
              and d.fonte in :fontes
              and (:todosAlunos = true or d.studentId in :alunos)
              and (:todasProvas = true or d.provaId in :provas)
              and (:disciplina is null or coalesce(t.disciplina,d.disciplina) = :disciplina)
            """ + " and (:ocultarModoProvaAberto = false or not exists (" + MODO_PROVA_ABERTO + ")) ";

    @Query("select new com.dat.dateca.domain.desempenho.ContagemTopicoDia("
            + "coalesce(t.topico,d.topico), d.dia, count(d), sum(case when d.acertou = true then 1L else 0L end)) "
            + "from DesempenhoQuestao d left join ClassificacaoAtual t on t.id=d.provaQuestaoId " + FILTRO_ATUAL + " group by coalesce(t.topico,d.topico), d.dia")
    List<ContagemTopicoDia> contarPorTopicoEDiaAtual(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina,
            @Param("ocultarModoProvaAberto") boolean ocultarModoProvaAberto, @Param("hoje") LocalDate hoje);

    @Query("select new com.dat.dateca.domain.desempenho.ContagemAlunosTopico(coalesce(t.topico,d.topico), count(distinct d.studentId)) "
            + "from DesempenhoQuestao d left join ClassificacaoAtual t on t.id=d.provaQuestaoId " + FILTRO_ATUAL + " group by coalesce(t.topico,d.topico)")
    List<ContagemAlunosTopico> contarAlunosPorTopicoAtual(
            @Param("de") LocalDate de, @Param("ate") LocalDate ate, @Param("fontes") Collection<FonteDesempenho> fontes,
            @Param("todosAlunos") boolean todosAlunos, @Param("alunos") Collection<UUID> alunos,
            @Param("todasProvas") boolean todasProvas, @Param("provas") Collection<UUID> provas,
            @Param("disciplina") String disciplina,
            @Param("ocultarModoProvaAberto") boolean ocultarModoProvaAberto, @Param("hoje") LocalDate hoje);

    @Query("select new com.dat.dateca.avaliacoes.contracts.HistoricoDeRespostas$Resposta(d.provaQuestaoId, d.acertou) "
            + "from DesempenhoQuestao d where d.studentId = :aluno and d.respondida = true order by d.respondidoEm")
    List<com.dat.dateca.avaliacoes.contracts.HistoricoDeRespostas.Resposta> respostas(@Param("aluno") UUID aluno);

    // Gamificação: sequência de estudo, metas, conquistas e ranking semanal.

    /** Dias (de Brasília) em que o aluno respondeu ao menos uma questão, de qualquer fonte. */
    @Query("select distinct d.dia from DesempenhoQuestao d where d.studentId = :aluno and d.respondida = true")
    List<LocalDate> diasDeEstudo(@Param("aluno") UUID aluno);

    @Query("select count(d) from DesempenhoQuestao d where d.studentId = :aluno and d.respondida = true "
            + "and d.dia between :de and :ate")
    long contarRespondidas(@Param("aluno") UUID aluno, @Param("de") LocalDate de, @Param("ate") LocalDate ate);

    @Query("select count(distinct d.referenciaId) from DesempenhoQuestao d where d.studentId = :aluno and d.fonte = :fonte")
    long contarReferencias(@Param("aluno") UUID aluno, @Param("fonte") FonteDesempenho fonte);

    /** Provas em que o aluno acertou tudo, com pelo menos {@code minimo} questões e gabarito já liberado. */
    @Query("select d.referenciaId from DesempenhoQuestao d where d.studentId = :aluno and d.fonte = :fonte "
            + "and not exists (" + MODO_PROVA_ABERTO + ") group by d.referenciaId "
            + "having count(d) >= :minimo and sum(case when d.acertou = true then 1L else 0L end) = count(d)")
    List<UUID> referenciasGabaritadas(@Param("aluno") UUID aluno, @Param("fonte") FonteDesempenho fonte,
                                      @Param("minimo") long minimo, @Param("hoje") LocalDate hoje);

    /** Acertos do aluno que contam no ranking semanal, deixando de fora as linhas {@code excluir}. */
    @Query("select count(d) from DesempenhoQuestao d where d.studentId = :aluno and d.dia between :de and :ate "
            + "and d.respondida = true and d.acertou = true and d.fonte <> :revisao and d.id not in :excluir "
            + "and not exists (" + MODO_PROVA_ABERTO + ")")
    long contarAcertosExceto(@Param("aluno") UUID aluno, @Param("de") LocalDate de, @Param("ate") LocalDate ate,
                             @Param("revisao") FonteDesempenho revisao, @Param("hoje") LocalDate hoje,
                             @Param("excluir") Collection<UUID> excluir);

    /** Respostas e acertos por aluno no período, sem revisões e sem provas em modo prova ainda abertas. */
    @Query("select new com.dat.dateca.domain.desempenho.ContagemAluno(d.studentId, count(d), "
            + "sum(case when d.acertou = true then 1L else 0L end)) from DesempenhoQuestao d "
            + "where d.studentId in :alunos and d.dia between :de and :ate and d.respondida = true "
            + "and d.fonte <> :revisao and not exists (" + MODO_PROVA_ABERTO + ") group by d.studentId")
    List<ContagemAluno> contarPorAluno(@Param("alunos") Collection<UUID> alunos, @Param("de") LocalDate de,
                                       @Param("ate") LocalDate ate, @Param("revisao") FonteDesempenho revisao,
                                       @Param("hoje") LocalDate hoje);

}
