package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.domain.caderno.CadernoItemRepository;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class EstudoDoAlunoJpa implements EstudoDoAluno {
    /** Para contar "desde sempre" num {@code between}. */
    private static final LocalDate INICIO = LocalDate.of(2000, 1, 1);
    /** "in ()" é inválido no MySQL. */
    private static final List<UUID> NENHUMA = List.of(new UUID(0, 0));

    private final DesempenhoQuestaoRepository desempenho;
    private final CadernoItemRepository caderno;
    private final JdbcTemplate db;

    @Override
    public List<LocalDate> diasDeEstudo(UUID aluno) {
        return desempenho.diasDeEstudo(aluno);
    }

    @Override
    public long respondidas(UUID aluno, LocalDate de, LocalDate ate) {
        return desempenho.contarRespondidas(aluno, de, ate);
    }

    @Override
    public Totais totais(UUID aluno, LocalDate hoje, long minimoGabarito) {
        return new Totais(desempenho.contarRespondidas(aluno, INICIO, hoje),
                desempenho.contarReferencias(aluno, FonteDesempenho.PROVA),
                desempenho.contarReferencias(aluno, FonteDesempenho.SIMULADO),
                desempenho.contarReferencias(aluno, FonteDesempenho.REVISAO),
                !desempenho.referenciasGabaritadas(aluno, FonteDesempenho.PROVA, minimoGabarito, hoje).isEmpty(),
                caderno.countByStudentIdAndConcluidoEmIsNotNull(aluno));
    }

    @Override
    public List<Periodo> noPeriodo(Collection<UUID> alunos, LocalDate de, LocalDate ate, LocalDate hoje) {
        if (alunos.isEmpty()) return List.of();
        return desempenho.contarPorAluno(alunos, de, ate, FonteDesempenho.REVISAO, hoje).stream()
                .map(c -> new Periodo(c.studentId(), c.respondidas(), c.acertos())).toList();
    }

    @Override
    public long acertosExceto(UUID aluno, LocalDate de, LocalDate ate, LocalDate hoje, Collection<UUID> respostas) {
        return desempenho.contarAcertosExceto(aluno, de, ate, FonteDesempenho.REVISAO, hoje,
                respostas.isEmpty() ? NENHUMA : respostas);
    }

    /*
     * A primeira resposta de cada questão (pela origem, que sobrevive às versões da prova) é procurada em todo o
     * histórico até o fim do período e só pontua se caiu dentro dele. Gabarito retido fica fora, como no ranking
     * semanal, e provas de alunos também: o autor conhece o gabarito. As três partes se juntam pelos dias de estudo:
     * quem pontuou estudou no período.
     */
    private static final String PONTOS = """
            with primeira as (
              select d.student_id, d.acertou, d.dia,
                     row_number() over (partition by d.student_id, coalesce(d.origem_id, d.prova_questao_id)
                                        order by d.respondido_em, d.id) as ordem
              from desempenho_questao d join prova p on p.id = d.prova_id
              where d.respondida and d.fonte in ('PROVA', 'QUIZ', 'SIMULADO') and d.dia <= ?
                and (p.usuario_importador_id is not null or p.oficial)
                and not (p.gabarito_ao_final and (p.data_encerramento is null or p.data_encerramento >= ?))
                %1$s
            ), questoes as (
              select student_id, count(*) as primeiras, sum(case when acertou then 1 else 0 end) as acertos
              from primeira where ordem = 1 and dia between ? and ? group by student_id
            ), revisoes as (
              select d.student_id, count(*) as revisoes, sum(case when d.acertou then 1 else 0 end) as certas
              from desempenho_questao d
              where d.respondida and d.fonte = 'REVISAO' and d.dia between ? and ? %1$s group by d.student_id
            ), dias as (
              select d.student_id, count(distinct d.dia) as dias from desempenho_questao d
              where d.respondida and d.dia between ? and ? %1$s group by d.student_id
            )
            select bin_to_uuid(x.student_id), coalesce(q.primeiras, 0), coalesce(q.acertos, 0),
                   coalesce(r.revisoes, 0), coalesce(r.certas, 0), x.dias
            from dias x left join questoes q on q.student_id = x.student_id
                        left join revisoes r on r.student_id = x.student_id
            """;

    @Override
    public List<Pontos> pontos(Collection<UUID> alunos, LocalDate de, LocalDate ate, LocalDate hoje) {
        if (alunos != null && alunos.isEmpty()) return List.of();
        String filtro = alunos == null ? ""
                : "and d.student_id in (" + String.join(",", Collections.nCopies(alunos.size(), "uuid_to_bin(?)")) + ")";
        List<Object> ids = alunos == null ? List.of() : alunos.stream().map(UUID::toString).map(Object.class::cast).toList();
        List<Object> parametros = new ArrayList<>();
        parametros.add(ate);
        parametros.add(hoje);
        parametros.addAll(ids);
        parametros.add(de);
        parametros.add(ate);
        parametros.add(de);
        parametros.add(ate);
        parametros.addAll(ids);
        parametros.add(de);
        parametros.add(ate);
        parametros.addAll(ids);
        return db.query(PONTOS.formatted(filtro), (r, i) -> new Pontos(UUID.fromString(r.getString(1)), r.getLong(2),
                r.getLong(3), r.getLong(4), r.getLong(5), r.getLong(6)), parametros.toArray());
    }
}
