package com.dat.dateca.instituicoes.infrastructure;

import com.dat.dateca.instituicoes.application.RegistroPessoas;
import com.dat.dateca.instituicoes.domain.ConflitoInstitucional;
import com.dat.dateca.instituicoes.domain.Convite;
import com.dat.dateca.instituicoes.domain.Membro;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Instantes em TIMESTAMP gravados com from_unixtime e lidos com unix_timestamp, como em RegistroInstituicoesSql. */
@Repository
@RequiredArgsConstructor
class RegistroPessoasSql implements RegistroPessoas {
    private static final String CONVITE = """
            select id,instituicao_id,papel,email,unix_timestamp(criado_em) criado_s,unix_timestamp(expira_em) expira_s,
                   situacao,unix_timestamp(respondido_em) respondido_s from instituicao_convite
            """;
    private static final String MEMBRO = """
            select id,instituicao_id,conta_id,papel,nome,email,unix_timestamp(entrou_em) entrou_s from instituicao_membro
            """;

    private final JdbcTemplate db;

    @Override
    public Convite criar(long instituicao, PapelNaInstituicao papel, String email, String digest, Instant expiraEm, long autor) {
        var chave = new GeneratedKeyHolder();
        db.update(c -> {
            PreparedStatement ps = c.prepareStatement("""
                    insert into instituicao_convite(instituicao_id,papel,email,token_digest,expira_em,autor)
                    values (?,?,?,?,from_unixtime(?),?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, instituicao);
            ps.setString(2, papel.name());
            ps.setString(3, email);
            ps.setString(4, digest);
            ps.setBigDecimal(5, segundos(expiraEm));
            ps.setLong(6, autor);
            return ps;
        }, chave);
        return convite(Objects.requireNonNull(chave.getKey()).longValue()).orElseThrow();
    }

    @Override
    public List<Convite> convites(long instituicao, int limite) {
        return db.query(CONVITE + " where instituicao_id=? order by id desc limit ?", this::linhaConvite, instituicao, limite);
    }

    @Override
    public Optional<Convite> convite(long id) {
        return db.query(CONVITE + " where id=?", this::linhaConvite, id).stream().findFirst();
    }

    @Override
    public Optional<Convite> conviteDoToken(String digest) {
        return db.query(CONVITE + " where token_digest=?", this::linhaConvite, digest).stream().findFirst();
    }

    @Override
    public List<Convite> pendentesPara(String email, PapelNaInstituicao papel) {
        return db.query(CONVITE + " where email=? and papel=? and situacao='PENDENTE' order by id desc", this::linhaConvite,
                email, papel.name());
    }

    @Override
    public List<Convite> pendentes(long instituicao) {
        return db.query(CONVITE + " where instituicao_id=? and situacao='PENDENTE'", this::linhaConvite, instituicao);
    }

    @Override
    public void responder(long convite, Convite.Situacao situacao, Instant quando, Long conta) {
        db.update("update instituicao_convite set situacao=?,respondido_em=from_unixtime(?),conta_id=? where id=?",
                situacao.name(), segundos(quando), conta, convite);
    }

    @Override
    public Membro entrar(Convite convite, long conta, String nome, Instant quando) {
        var chave = new GeneratedKeyHolder();
        try {
            db.update(c -> {
                PreparedStatement ps = c.prepareStatement("""
                        insert into instituicao_membro(instituicao_id,conta_id,papel,nome,email,convite_id,entrou_em)
                        values (?,?,?,?,?,?,from_unixtime(?))""", Statement.RETURN_GENERATED_KEYS);
                ps.setLong(1, convite.instituicao());
                ps.setLong(2, conta);
                ps.setString(3, convite.papel().name());
                ps.setString(4, nome.length() <= 255 ? nome : nome.substring(0, 255));
                ps.setString(5, convite.email());
                ps.setLong(6, convite.id());
                ps.setBigDecimal(7, segundos(quando));
                return ps;
            }, chave);
        } catch (DuplicateKeyException e) {
            throw new ConflitoInstitucional("Sua conta já participa de uma instituição. Saia dela antes de aceitar.");
        }
        return membro(Objects.requireNonNull(chave.getKey()).longValue()).orElseThrow();
    }

    @Override
    public List<Membro> membros(long instituicao) {
        return db.query(MEMBRO + " where instituicao_id=? and saiu_em is null order by papel,nome", this::linhaMembro, instituicao);
    }

    @Override
    public Optional<Membro> membro(long id) {
        return db.query(MEMBRO + " where id=? and saiu_em is null", this::linhaMembro, id).stream().findFirst();
    }

    @Override
    public Optional<Membro> participacao(long conta) {
        return db.query(MEMBRO + " where conta_ativa=?", this::linhaMembro, conta).stream().findFirst();
    }

    @Override
    public Optional<String> ultimoNome(long conta) {
        return db.queryForList("select nome from instituicao_membro where conta_id=? order by id desc limit 1", String.class, conta)
                .stream().findFirst();
    }

    @Override
    public void sair(long membro, Membro.Saida saida, long autor, Instant quando) {
        db.update("update instituicao_membro set saiu_em=from_unixtime(?),saida=?,saida_autor=? where id=? and saiu_em is null",
                segundos(quando), saida.name(), autor, membro);
    }

    private Convite linhaConvite(ResultSet rs, int n) throws SQLException {
        return new Convite(rs.getLong("id"), rs.getLong("instituicao_id"), PapelNaInstituicao.valueOf(rs.getString("papel")),
                rs.getString("email"), instante(rs, "criado_s"), instante(rs, "expira_s"),
                Convite.Situacao.valueOf(rs.getString("situacao")), instante(rs, "respondido_s"));
    }

    private Membro linhaMembro(ResultSet rs, int n) throws SQLException {
        return new Membro(rs.getLong("id"), rs.getLong("instituicao_id"), rs.getLong("conta_id"),
                PapelNaInstituicao.valueOf(rs.getString("papel")), rs.getString("nome"), rs.getString("email"),
                instante(rs, "entrou_s"));
    }

    private static BigDecimal segundos(Instant instante) {
        return instante == null ? null : BigDecimal.valueOf(instante.getEpochSecond()).add(BigDecimal.valueOf(instante.getNano(), 9));
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        BigDecimal s = rs.getBigDecimal(coluna);
        return s == null ? null : Instant.ofEpochSecond(0, s.movePointRight(9).longValue());
    }
}
