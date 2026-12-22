package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.domain.simulado.BancoDeTreino;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class BancoDeTreinoSql implements BancoDeTreino {
    private static final String CHAVE = "bin_to_uuid(coalesce(o.source_draft_question_id, o.id, q.id))";

    private final NamedParameterJdbcTemplate db;

    @Override
    public List<Questao> questoes(Collection<Long> segmentos) {
        if (segmentos.isEmpty()) return List.of();
        return db.query("select bin_to_uuid(q.id), " + CHAVE + """
                , e.institution, e.year
                from prova_questao q join prova p on p.id = q.prova_id
                left join exam_questions o on o.id = q.origem_id
                left join exams e on e.id = o.exam_id
                where p.oficial and p.publicada and p.visibilidade = 'TODOS' and p.segmento_id in (:segmentos)
                  and p.proxima_versao_id is null and q.correct_answer is not null and trim(q.statement) <> ''
                """, Map.of("segmentos", segmentos), (r, i) -> new Questao(UUID.fromString(r.getString(1)),
                UUID.fromString(r.getString(2)), r.getString(3), r.getObject(4, Integer.class)));
    }

    @Override
    public Map<UUID, UUID> chaves(Collection<UUID> questoes) {
        if (questoes.isEmpty()) return Map.of();
        Map<UUID, UUID> chaves = new HashMap<>();
        db.query("select bin_to_uuid(q.id), " + CHAVE + """
                \sfrom prova_questao q left join exam_questions o on o.id = q.origem_id
                where q.id in (:ids)
                """, Map.of("ids", questoes.stream().map(BancoDeTreinoSql::bytes).toList()), (RowCallbackHandler) r ->
                chaves.put(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2))));
        return chaves;
    }

    /** Compara pela chave primária, sem converter cada linha da tabela. */
    private static byte[] bytes(UUID id) {
        return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits())
                .putLong(id.getLeastSignificantBits()).array();
    }

    @Override
    public Set<UUID> protegidas(UUID aluno, LocalDateTime agora) {
        return new HashSet<>(db.query("select distinct " + CHAVE + """
                \sfrom prova p join prova_questao q on q.prova_id = p.id
                left join exam_questions o on o.id = q.origem_id
                where p.publicada and p.retirada_em is null
                  and (p.data_encerramento is null or p.data_encerramento >= :hoje)
                  and (p.gabarito_ao_final or not exists (
                       select 1 from prova_submissao s where s.prova_id = p.id and s.student_id = uuid_to_bin(:aluno)))
                  and ((p.oficial and (p.gabarito_ao_final or p.duracao_minutos is not null or p.data_abertura > :hoje
                                       or (p.data_abertura = :hoje and p.hora_abertura > :hora)))
                    or exists (select 1 from turma_convocacao c
                               where c.prova_id = p.id and c.aluno_id = uuid_to_bin(:aluno) and c.dispensado_em is null)
                    or ((p.gabarito_ao_final or p.duracao_minutos is not null) and exists (
                        select 1 from prova_tentativa t where t.prova_id = p.id and t.student_id = uuid_to_bin(:aluno))))
                """, Map.of("aluno", aluno.toString(), "hoje", agora.toLocalDate(), "hora", agora.toLocalTime()),
                (r, i) -> UUID.fromString(r.getString(1))));
    }
}
