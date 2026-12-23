package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.application.RegistroTurmas;
import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.MovimentoDaTurma;
import com.dat.dateca.academico.contracts.TurmaDocente;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroTurmasSql implements RegistroTurmas {
    private static final String BASE = "select t.* from turma t ";
    private static final RowMapper<TurmaDocente> MAPA = (r, i) -> new TurmaDocente(
            UUID.fromString(r.getString("id")), r.getString("nome"), r.getString("disciplina"),
            r.getString("periodo"), r.getBoolean("ativa"), r.getString("convite"),
            r.getObject("validade", LocalDate.class), r.getObject("instituicao_id", Long.class), null);

    private final JdbcTemplate db;

    @Override
    public Optional<TurmaDocente> travarDoDocente(UUID turma, long conta) {
        return db.query(BASE + "where t.id=? and t.docente_id=? for update", MAPA, turma.toString(), conta)
                .stream().findFirst();
    }

    @Override
    public Optional<TurmaDocente> travarPeloConvite(UUID convite, LocalDate hoje) {
        return db.query(BASE + "where t.ativa and t.convite=? and t.validade>=? for update", MAPA,
                convite.toString(), hoje).stream().findFirst();
    }

    @Override
    public Optional<Long> docente(UUID turma) {
        return db.queryForList("select docente_id from turma where id=?", Long.class, turma.toString()).stream().findFirst();
    }

    @Override
    public Optional<TurmaDocente> travarPorId(UUID turma) {
        return db.query(BASE + "where t.id=? for update", MAPA, turma.toString()).stream().findFirst();
    }

    @Override
    public void travar(UUID turma) {
        db.queryForList("select id from turma where id=? for update", String.class, turma.toString());
    }

    @Override
    public List<TurmaDocente> doDocente(long conta) {
        return db.query(BASE + "where t.docente_id=? order by ativa desc, criada_em desc", MAPA, conta);
    }

    @Override
    public void criar(UUID turma, long conta, String nome, String disciplina, String periodo, Long instituicao) {
        db.update("insert into turma(id,docente_id,nome,disciplina,periodo,instituicao_id) values (?,?,?,?,?,?)",
                turma.toString(), conta, nome, disciplina, periodo, instituicao);
    }

    @Override
    public void arquivar(UUID turma, boolean arquivada) {
        db.update("update turma set ativa=?, convite=null, validade=null where id=?", !arquivada, turma.toString());
    }

    @Override
    public void convidar(UUID turma, UUID convite, LocalDate validade) {
        db.update("update turma set convite=?,validade=? where id=?",
                convite == null ? null : convite.toString(), validade, turma.toString());
    }

    @Override
    public Optional<Boolean> travarMatricula(UUID turma, UUID aluno) {
        return db.queryForList("select ativa from turma_matricula where turma_id=? and aluno_id=uuid_to_bin(?) for update",
                Boolean.class, turma.toString(), aluno.toString()).stream().findFirst();
    }

    @Override
    public void matricular(UUID turma, UUID aluno, long autor, boolean entrada) {
        db.update("""
                insert into turma_matricula(turma_id,aluno_id,ativa) values (?,uuid_to_bin(?),?)
                on duplicate key update ativa=?
                """, turma.toString(), aluno.toString(), entrada, entrada);
        db.update("insert into turma_movimento(turma_id,aluno_id,autor_id,entrada) values (?,uuid_to_bin(?),?,?)",
                turma.toString(), aluno.toString(), autor, entrada);
    }

    @Override
    public List<AlunoDaTurma> matriculados(UUID turma) {
        return db.query("""
                select bin_to_uuid(s.id),s.name from turma_matricula m join student s on s.id=m.aluno_id
                where m.turma_id=? and m.ativa order by s.name,s.id
                """, (r, i) -> new AlunoDaTurma(UUID.fromString(r.getString(1)), r.getString(2)), turma.toString());
    }

    @Override
    public List<MovimentoDaTurma> movimentos(UUID turma) {
        return db.query("""
                select s.name,m.entrada,m.registrado_em from turma_movimento m join student s on s.id=m.aluno_id
                where m.turma_id=? order by m.id desc
                """, (r, i) -> new MovimentoDaTurma(r.getString(1), r.getBoolean(2),
                r.getObject(3, LocalDateTime.class)), turma.toString());
    }

    @Override
    public List<TurmaDocente> doAluno(UUID aluno) {
        return db.query("""
                select t.id,t.nome,t.disciplina,t.periodo,t.ativa,t.instituicao_id from turma t
                join turma_matricula m on m.turma_id=t.id where m.aluno_id=uuid_to_bin(?) and m.ativa order by t.nome
                """, (r, i) -> new TurmaDocente(UUID.fromString(r.getString(1)), r.getString(2), r.getString(3),
                r.getString(4), r.getBoolean(5), null, null, r.getObject(6, Long.class), null), aluno.toString());
    }

    @Override
    public List<DaInstituicao> daInstituicao(long instituicao) {
        return db.query("""
                select t.*, (select count(*) from turma_matricula m where m.turma_id=t.id and m.ativa) alunos
                from turma t where t.instituicao_id=? order by t.ativa desc, t.nome, t.criada_em
                """, (r, i) -> new DaInstituicao(MAPA.mapRow(r, i), r.getLong("docente_id"), r.getInt("alunos")), instituicao);
    }

    @Override
    public List<Matricula> matriculasNaInstituicao(long instituicao, long contaAluno) {
        return db.query("""
                select m.turma_id, bin_to_uuid(m.aluno_id) from turma_matricula m join turma t on t.id=m.turma_id
                join student s on s.id=m.aluno_id where t.instituicao_id=? and s.usuario_id=? and m.ativa
                order by m.turma_id for update
                """, (r, i) -> new Matricula(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2))),
                instituicao, contaAluno);
    }

    @Override
    public Map<UUID, String> nomes(Collection<UUID> turmas) {
        Map<UUID, String> nomes = new HashMap<>();
        db.query("select id,nome from turma where id in (" + String.join(",", Collections.nCopies(turmas.size(), "?")) + ")",
                r -> { nomes.put(UUID.fromString(r.getString(1)), r.getString(2)); },
                turmas.stream().map(UUID::toString).toArray());
        return nomes;
    }
}
