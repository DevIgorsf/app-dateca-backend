package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.application.RegistroFaculdades;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroFaculdadesSql implements RegistroFaculdades {
    private static final String CAMPOS = "f.id, f.nome, f.sigla, f.cidade, f.uf, f.situacao, f.criada_em";
    private static final RowMapper<Faculdade> MAPA = (r, i) -> new Faculdade(r.getLong("id"), r.getString("nome"),
            r.getString("sigla"), r.getString("cidade"), r.getString("uf"), Situacao.valueOf(r.getString("situacao")),
            r.getTimestamp("criada_em").toInstant());

    private final JdbcTemplate db;

    @Override
    public List<Faculdade> buscarAtivas(String texto, int limite) {
        String filtro = "%" + (texto == null ? "" : texto.strip()) + "%";
        return db.query("select " + CAMPOS + " from faculdade f where f.situacao = 'ATIVA' "
                        + "and (f.nome like ? or f.sigla like ? or f.cidade like ?) order by f.nome limit ?",
                MAPA, filtro, filtro, filtro, limite);
    }

    @Override
    public List<ComAlunos> listar(Situacao situacao) {
        String sql = "select " + CAMPOS + ", (select count(*) from student s where s.faculdade_id = f.id) alunos "
                + "from faculdade f " + (situacao == null ? "" : "where f.situacao = ? ")
                + "order by f.situacao = 'ATIVA', case when f.situacao = 'SUGERIDA' then f.criada_em end, f.nome";
        RowMapper<ComAlunos> mapa = (r, i) -> new ComAlunos(MAPA.mapRow(r, i), r.getLong("alunos"));
        return situacao == null ? db.query(sql, mapa) : db.query(sql, mapa, situacao.name());
    }

    @Override
    public List<Faculdade> ativas() {
        return db.query("select " + CAMPOS + " from faculdade f where f.situacao = 'ATIVA'", MAPA);
    }

    @Override
    public Optional<Faculdade> porId(long id) {
        return db.query("select " + CAMPOS + " from faculdade f where f.id = ?", MAPA, id).stream().findFirst();
    }

    @Override
    public Optional<Faculdade> porNome(String nome) {
        return db.query("select " + CAMPOS + " from faculdade f where f.nome = ?", MAPA, nome).stream().findFirst();
    }

    @Override
    public Optional<Faculdade> travar(long id) {
        return db.query("select " + CAMPOS + " from faculdade f where f.id = ? for update", MAPA, id)
                .stream().findFirst();
    }

    @Override
    public long criar(Dados dados, Situacao situacao, UUID sugeridaPor, Instant em) {
        var chave = new GeneratedKeyHolder();
        db.update(c -> {
            PreparedStatement ps = c.prepareStatement("insert into faculdade (nome, sigla, cidade, uf, situacao, "
                    + "sugerida_por, criada_em) values (?, ?, ?, ?, ?, uuid_to_bin(?), ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, dados.nome());
            ps.setString(2, dados.sigla());
            ps.setString(3, dados.cidade());
            ps.setString(4, dados.uf());
            ps.setString(5, situacao.name());
            ps.setString(6, sugeridaPor == null ? null : sugeridaPor.toString());
            ps.setTimestamp(7, Timestamp.from(em));
            return ps;
        }, chave);
        return Objects.requireNonNull(chave.getKey()).longValue();
    }

    @Override
    public void editar(long id, Dados dados) {
        db.update("update faculdade set nome = ?, sigla = ?, cidade = ?, uf = ? where id = ?",
                dados.nome(), dados.sigla(), dados.cidade(), dados.uf(), id);
    }

    @Override
    public void aprovar(long id) {
        db.update("update faculdade set situacao = 'ATIVA' where id = ?", id);
    }

    @Override
    public void excluir(long id) {
        db.update("update student set faculdade_id = null where faculdade_id = ?", id);
        db.update("delete from faculdade where id = ?", id);
    }

    @Override
    public long alunos(long faculdade) {
        Long total = db.queryForObject("select count(*) from student where faculdade_id = ?", Long.class, faculdade);
        return total == null ? 0 : total;
    }

    @Override
    public int moverAlunos(long de, long para) {
        return db.update("update student set faculdade_id = ? where faculdade_id = ?", para, de);
    }

    @Override
    public Optional<Long> doAluno(UUID aluno) {
        return db.query("select faculdade_id from student where id = uuid_to_bin(?)",
                (r, i) -> r.getObject("faculdade_id", Long.class), aluno.toString()).stream()
                .filter(Objects::nonNull).findFirst();
    }

    @Override
    public void escolher(UUID aluno, Long faculdade) {
        db.update("update student set faculdade_id = ? where id = uuid_to_bin(?)", faculdade, aluno.toString());
    }

    @Override
    public Map<UUID, Long> alunosDasAtivas() {
        Map<UUID, Long> alunos = new HashMap<>();
        db.query("select bin_to_uuid(s.id) aluno, s.faculdade_id from student s join faculdade f "
                + "on f.id = s.faculdade_id where f.situacao = 'ATIVA'", r -> {
            alunos.put(UUID.fromString(r.getString("aluno")), r.getLong("faculdade_id"));
        });
        return alunos;
    }
}
