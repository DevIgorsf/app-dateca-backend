package com.dat.dateca.instituicoes.infrastructure;

import com.dat.dateca.instituicoes.application.RegistroInstituicoes;
import com.dat.dateca.instituicoes.domain.ConflitoInstitucional;
import com.dat.dateca.instituicoes.domain.Contrato;
import com.dat.dateca.instituicoes.domain.Instituicao;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;

/** Instantes em TIMESTAMP gravados com from_unixtime e lidos com unix_timestamp, como em RegistroAcessosSql. */
@Repository
@RequiredArgsConstructor
class RegistroInstituicoesSql implements RegistroInstituicoes {
    private static final String INSTITUICAO = "select id,nome,documento,situacao,unix_timestamp(criada_em) criada_s from instituicao";
    private static final String CONTRATO = """
            select id,instituicao_id,inicio,fim,vagas_professor,vagas_aluno,observacao,unix_timestamp(encerrado_em) encerrado_s,
                   encerrado_por,motivo_encerramento from contrato_institucional
            """;

    private final JdbcTemplate db;

    @Override
    public List<Instituicao> instituicoes() {
        return db.query(INSTITUICAO + " order by nome", this::linhaInstituicao);
    }

    @Override
    public Optional<Instituicao> instituicao(long id) {
        return db.query(INSTITUICAO + " where id=?", this::linhaInstituicao, id).stream().findFirst();
    }

    @Override
    public Optional<Instituicao> reservar(long id) {
        return db.query(INSTITUICAO + " where id=? for update", this::linhaInstituicao, id).stream().findFirst();
    }

    @Override
    public Instituicao criar(Instituicao i, long autor) {
        var chave = new GeneratedKeyHolder();
        semRepeticao(() -> db.update(c -> {
            PreparedStatement ps = c.prepareStatement("insert into instituicao(nome,documento,situacao,autor) values (?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, i.nome());
            ps.setString(2, i.documento());
            ps.setString(3, i.situacao().name());
            ps.setLong(4, autor);
            return ps;
        }, chave));
        return instituicao(Objects.requireNonNull(chave.getKey()).longValue()).orElseThrow();
    }

    @Override
    public void salvar(Instituicao i) {
        semRepeticao(() -> db.update("update instituicao set nome=?,documento=?,situacao=? where id=?",
                i.nome(), i.documento(), i.situacao().name(), i.id()));
    }

    @Override
    public List<Contrato> contratos(long instituicao) {
        return comSegmentos(db.query(CONTRATO + " where instituicao_id=? order by inicio", this::linhaContrato, instituicao));
    }

    @Override
    public List<Contrato> contratos() {
        return comSegmentos(db.query(CONTRATO + " order by inicio", this::linhaContrato));
    }

    @Override
    public Contrato criar(Contrato k, long autor) {
        var chave = new GeneratedKeyHolder();
        db.update(c -> {
            PreparedStatement ps = c.prepareStatement("""
                    insert into contrato_institucional(instituicao_id,inicio,fim,vagas_professor,vagas_aluno,observacao,autor)
                    values (?,?,?,?,?,?,?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, k.instituicao());
            ps.setObject(2, k.inicio());
            ps.setObject(3, k.fim());
            ps.setInt(4, k.vagasProfessor());
            ps.setInt(5, k.vagasAluno());
            ps.setString(6, k.observacao());
            ps.setLong(7, autor);
            return ps;
        }, chave);
        long id = Objects.requireNonNull(chave.getKey()).longValue();
        gravarSegmentos(id, k.segmentos());
        return contratos(k.instituicao()).stream().filter(c -> c.id() == id).findFirst().orElseThrow();
    }

    @Override
    public void salvar(Contrato k) {
        db.update("""
                update contrato_institucional set inicio=?,fim=?,vagas_professor=?,vagas_aluno=?,observacao=?,
                  encerrado_em=if(? is null, null, from_unixtime(?)),encerrado_por=?,motivo_encerramento=? where id=?""",
                k.inicio(), k.fim(), k.vagasProfessor(), k.vagasAluno(), k.observacao(),
                segundos(k.encerradoEm()), segundos(k.encerradoEm()), k.encerradoPor(), k.motivoEncerramento(), k.id());
        db.update("delete from contrato_segmento where contrato_id=?", k.id());
        gravarSegmentos(k.id(), k.segmentos());
    }

    @Override
    public Map<Long, String> segmentos() {
        var nomes = new HashMap<Long, String>();
        db.query("select id,nome from segmento", rs -> { nomes.put(rs.getLong("id"), rs.getString("nome")); });
        return nomes;
    }

    @Override
    public void registrar(long instituicao, long autor, String acao, String anterior, String posterior) {
        db.update("insert into instituicao_historico(instituicao_id,autor,acao,anterior,posterior) values (?,?,?,?,?)",
                instituicao, autor, acao, corte(anterior), corte(posterior));
    }

    @Override
    public List<Evento> historico(long instituicao, int limite) {
        return db.query("""
                select autor,acao,anterior,posterior,unix_timestamp(criado_em) criado_s from instituicao_historico
                where instituicao_id=? order by id desc limit ?""",
                (rs, n) -> new Evento(rs.getLong("autor"), rs.getString("acao"), rs.getString("anterior"),
                        rs.getString("posterior"), instante(rs, "criado_s")), instituicao, limite);
    }

    private void gravarSegmentos(long contrato, Set<Long> segmentos) {
        for (Long s : segmentos) db.update("insert into contrato_segmento(contrato_id,segmento_id) values (?,?)", contrato, s);
    }

    private List<Contrato> comSegmentos(List<Contrato> contratos) {
        if (contratos.isEmpty()) return contratos;
        var porContrato = new HashMap<Long, Set<Long>>();
        db.query("select contrato_id,segmento_id from contrato_segmento",
                rs -> { porContrato.computeIfAbsent(rs.getLong(1), k -> new HashSet<>()).add(rs.getLong(2)); });
        return contratos.stream().map(c -> new Contrato(c.id(), c.instituicao(), c.inicio(), c.fim(), c.vagasProfessor(), c.vagasAluno(),
                porContrato.getOrDefault(c.id(), c.segmentos()), c.observacao(), c.encerradoEm(), c.encerradoPor(),
                c.motivoEncerramento())).toList();
    }

    private Instituicao linhaInstituicao(ResultSet rs, int n) throws SQLException {
        return new Instituicao(rs.getLong("id"), rs.getString("nome"), rs.getString("documento"),
                Instituicao.Situacao.valueOf(rs.getString("situacao")), instante(rs, "criada_s"));
    }

    /** Segmentos completados por comSegmentos; o marcador só satisfaz a validação na leitura. */
    private Contrato linhaContrato(ResultSet rs, int n) throws SQLException {
        return new Contrato(rs.getLong("id"), rs.getLong("instituicao_id"), rs.getObject("inicio", LocalDate.class),
                rs.getObject("fim", LocalDate.class), rs.getInt("vagas_professor"), rs.getInt("vagas_aluno"), Set.of(-1L),
                rs.getString("observacao"), instante(rs, "encerrado_s"), rs.getObject("encerrado_por", Long.class),
                rs.getString("motivo_encerramento"));
    }

    private static void semRepeticao(Runnable gravar) {
        try {
            gravar.run();
        } catch (DuplicateKeyException e) {
            throw new ConflitoInstitucional("Já existe uma instituição com esse nome ou CNPJ.");
        }
    }

    private static BigDecimal segundos(Instant instante) {
        return instante == null ? null : BigDecimal.valueOf(instante.getEpochSecond()).add(BigDecimal.valueOf(instante.getNano(), 9));
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        BigDecimal s = rs.getBigDecimal(coluna);
        return s == null ? null : Instant.ofEpochSecond(0, s.movePointRight(9).longValue());
    }

    private static String corte(String texto) {
        return texto.length() <= 1000 ? texto : texto.substring(0, 999) + "…";
    }
}
