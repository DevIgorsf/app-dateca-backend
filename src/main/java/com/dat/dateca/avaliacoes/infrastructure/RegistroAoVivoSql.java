package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroAoVivo;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class RegistroAoVivoSql implements RegistroAoVivo {
    private static final String COLUNAS = """
            select bin_to_uuid(id), turma_id, bin_to_uuid(prova_id), docente, questao, fase, fase_desde, criada_em,
                   encerrada_em from aula_ao_vivo
            """;
    private static final RowMapper<Aula> AULA = (r, i) -> new Aula(UUID.fromString(r.getString(1)),
            UUID.fromString(r.getString(2)), UUID.fromString(r.getString(3)), r.getLong(4), r.getInt(5),
            Fase.valueOf(r.getString(6)), r.getTimestamp(7).toLocalDateTime(), r.getTimestamp(8).toLocalDateTime(),
            data(r.getTimestamp(9)));

    private final JdbcTemplate db;

    @Override
    public boolean abrir(Aula a) {
        try {
            db.update("""
                    insert into aula_ao_vivo (id, turma_id, prova_id, docente, questao, fase, fase_desde, criada_em)
                    values (uuid_to_bin(?), ?, uuid_to_bin(?), ?, ?, ?, ?, ?)
                    """, a.id().toString(), a.turma().toString(), a.prova().toString(), a.docente(), a.questao(),
                    a.fase().name(), a.faseDesde(), a.criadaEm());
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    @Override
    public Optional<Aula> travarAberta(UUID turma) {
        return db.query(COLUNAS + " where turma_aberta = ? for update", AULA, turma.toString()).stream().findFirst();
    }

    @Override
    public Optional<Aula> aberta(UUID turma) {
        return db.query(COLUNAS + " where turma_aberta = ?", AULA, turma.toString()).stream().findFirst();
    }

    @Override
    public Optional<Aula> aula(UUID id) {
        return db.query(COLUNAS + " where id = uuid_to_bin(?)", AULA, id.toString()).stream().findFirst();
    }

    @Override
    public Optional<Aula> travar(UUID id) {
        return db.query(COLUNAS + " where id = uuid_to_bin(?) for update", AULA, id.toString()).stream().findFirst();
    }

    @Override
    public Optional<Aula> recente(Collection<UUID> turmas, LocalDateTime desde) {
        if (turmas.isEmpty()) return Optional.empty();
        List<Object> parametros = new ArrayList<>(turmas.stream().map(UUID::toString).toList());
        parametros.add(desde);
        return db.query(COLUNAS + " where turma_id in (" + String.join(",", Collections.nCopies(turmas.size(), "?"))
                        + ") and (encerrada_em is null or encerrada_em >= ?) order by criada_em desc limit 1",
                AULA, parametros.toArray()).stream().findFirst();
    }

    @Override
    public void avancar(UUID aula, int questao, Fase fase, LocalDateTime desde) {
        db.update("""
                update aula_ao_vivo set questao = ?, fase = ?, fase_desde = ?,
                    encerrada_em = case when ? then ? else encerrada_em end
                where id = uuid_to_bin(?)
                """, questao, fase.name(), desde, fase == Fase.ENCERRADA, desde, aula.toString());
    }

    @Override
    public boolean responder(UUID aula, Resposta r, LocalDateTime em) {
        try {
            db.update("""
                    insert into aula_ao_vivo_resposta
                        (aula_id, student_id, prova_questao_id, alternativa, acertou, pontos, respondida_em)
                    values (uuid_to_bin(?), uuid_to_bin(?), uuid_to_bin(?), ?, ?, ?, ?)
                    """, aula.toString(), r.aluno().toString(), r.questao().toString(), String.valueOf(r.alternativa()),
                    r.acertou(), r.pontos(), em);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    @Override
    public List<Resposta> respostas(UUID aula) {
        return db.query("""
                select bin_to_uuid(student_id), bin_to_uuid(prova_questao_id), alternativa, acertou, pontos
                from aula_ao_vivo_resposta where aula_id = uuid_to_bin(?) order by respondida_em
                """, (r, i) -> new Resposta(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)),
                r.getString(3).charAt(0), r.getBoolean(4), r.getInt(5)), aula.toString());
    }

    private static LocalDateTime data(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
