package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroCobertura;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * O banco oficial segue o mesmo critério de BancoDeTreinoSql. Área e classificação vêm de tax_questao e o comentário
 * pode estar na questão ou na resolução do banco editorial.
 */
@Repository
@RequiredArgsConstructor
class CoberturaSql implements RegistroCobertura {
    private final JdbcTemplate db;

    @Override
    public List<Questao> questoes(long segmento) {
        return db.query("""
                select bin_to_uuid(coalesce(o.source_draft_question_id, o.id, q.id)) chave, t.disciplina area,
                       (t.especialidade is not null or t.assunto is not null) classificada, e.institution banca, e.year ano,
                       (nullif(trim(q.comment),'') is not null or nullif(trim(b.resolucao),'') is not null) comentada,
                       exists(select 1 from gabarito_conferido g where g.prova_id = p.id) conferida
                from prova_questao q join prova p on p.id = q.prova_id
                left join exam_questions o on o.id = q.origem_id
                left join exams e on e.id = o.exam_id
                left join tax_questao t on t.id = q.id
                left join banco_editorial b on b.questao = bin_to_uuid(q.id)
                where p.oficial and p.publicada and p.visibilidade = 'TODOS' and p.segmento_id = ? and p.retirada_em is null
                  and p.proxima_versao_id is null and q.correct_answer is not null and trim(q.statement) <> ''
                order by q.id
                """, (rs, n) -> new Questao(UUID.fromString(rs.getString("chave")), rs.getString("area"),
                rs.getBoolean("classificada"), rs.getString("banca"), rs.getObject("ano", Integer.class),
                rs.getBoolean("comentada"), rs.getBoolean("conferida")), segmento);
    }

    @Override
    public List<Meta> metas() {
        return db.query("select area,minimo from cobertura_meta order by ordem", (rs, n) -> new Meta(rs.getString("area"), rs.getInt("minimo")));
    }

    @Override
    public void substituirMetas(List<Meta> metas) {
        db.update("delete from cobertura_meta");
        for (int i = 0; i < metas.size(); i++)
            db.update("insert into cobertura_meta(area,ordem,minimo) values (?,?,?)", metas.get(i).area(), i + 1, metas.get(i).minimo());
    }

    @Override
    public Optional<ProvaOficial> prova(UUID id) {
        return db.query("select proxima_versao_id is null atual from prova where id = uuid_to_bin(?) and oficial",
                (rs, n) -> new ProvaOficial(id, rs.getBoolean("atual")), id.toString()).stream().findFirst();
    }

    @Override
    public Optional<Conferencia> conferencia(UUID prova) {
        return db.query("select autor,unix_timestamp(conferido_em) em from gabarito_conferido where prova_id = uuid_to_bin(?)",
                (rs, n) -> {
                    BigDecimal s = rs.getBigDecimal("em");
                    return new Conferencia(rs.getLong("autor"), Instant.ofEpochSecond(0, s.movePointRight(9).longValue()));
                }, prova.toString()).stream().findFirst();
    }

    @Override
    public void conferir(UUID prova, long autor) {
        db.update("insert ignore into gabarito_conferido(prova_id,autor) values (uuid_to_bin(?),?)", prova.toString(), autor);
    }

    @Override
    public void desfazerConferencia(UUID prova) {
        db.update("delete from gabarito_conferido where prova_id = uuid_to_bin(?)", prova.toString());
    }
}
