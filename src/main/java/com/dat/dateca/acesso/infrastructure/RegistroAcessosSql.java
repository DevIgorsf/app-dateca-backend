package com.dat.dateca.acesso.infrastructure;

import com.dat.dateca.acesso.application.RegistroAcessos;
import com.dat.dateca.acesso.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;

/**
 * Instantes gravados com from_unixtime e lidos com unix_timestamp, para não depender do fuso da API nem do banco.
 */
@Repository
@RequiredArgsConstructor
class RegistroAcessosSql implements RegistroAcessos {
    private static final String CONCESSAO = """
        select id,usuario_id,plano_id,tipo,motivo,autor,revogada_por,motivo_revogacao,
               unix_timestamp(inicio) inicio_s,unix_timestamp(fim) fim_s,unix_timestamp(revogada_em) revogada_s
        from concessao_acesso
        """;
    private static final RowMapper<Concessao> LINHA_CONCESSAO = (rs, n) -> new Concessao(rs.getLong("id"),
            rs.getLong("usuario_id"), rs.getLong("plano_id"), Concessao.Tipo.valueOf(rs.getString("tipo")),
            rs.getString("motivo"), instante(rs, "inicio_s"), instante(rs, "fim_s"), (Long) rs.getObject("autor", Long.class),
            instante(rs, "revogada_s"), rs.getObject("revogada_por", Long.class), rs.getString("motivo_revogacao"));

    private final JdbcTemplate db;

    @Override
    public List<Plano> planos() {
        return carregar("select * from plano order by publico, gratuito desc, nome");
    }

    @Override
    public Optional<Plano> reservarPlano(long id) {
        return carregar("select * from plano where id=? for update", id).stream().findFirst();
    }

    @Override
    public Plano gratuito(Publico publico) {
        return carregar("select * from plano where publico=? and gratuito", publico.name()).getFirst();
    }

    private List<Plano> carregar(String consulta, Object... parametros) {
        record Linha(long id, Publico publico, String nome, String descricao, boolean gratuito, boolean ativo, boolean piloto, boolean grupo,
                     long revisao) {}
        var linhas = db.query(consulta, (rs, n) -> new Linha(rs.getLong("id"), Publico.valueOf(rs.getString("publico")),
                rs.getString("nome"), rs.getString("descricao"), rs.getBoolean("gratuito"), rs.getBoolean("ativo"),
                rs.getBoolean("piloto"), rs.getBoolean("grupo"), rs.getLong("revisao")), parametros);
        if (linhas.isEmpty()) return List.of();
        var beneficios = new HashMap<Long, Map<Recurso, Beneficio>>();
        db.query("select plano_id,recurso,modo,limite from plano_beneficio", rs -> {
            // Um recurso retirado do código deixa de aparecer, sem impedir a leitura do plano.
            Recurso recurso = Arrays.stream(Recurso.values()).filter(r -> r.name().equals(texto(rs, "recurso"))).findFirst().orElse(null);
            if (recurso != null)
                beneficios.computeIfAbsent(rs.getLong("plano_id"), k -> new EnumMap<>(Recurso.class)).put(recurso,
                        new Beneficio(recurso, Modo.valueOf(rs.getString("modo")), rs.getObject("limite", Integer.class)));
        });
        var segmentos = new HashMap<Long, Set<Long>>();
        db.query("select plano_id,segmento_id from plano_segmento", rs -> {
            segmentos.computeIfAbsent(rs.getLong("plano_id"), k -> new HashSet<>()).add(rs.getLong("segmento_id"));
        });
        return linhas.stream().map(l -> new Plano(l.id(), l.publico(), l.nome(), l.descricao(), l.gratuito(), l.ativo(),
                l.piloto(), l.grupo(), l.revisao(), beneficios.getOrDefault(l.id(), Map.of()), segmentos.getOrDefault(l.id(), Set.of()))).toList();
    }

    @Override
    public Plano criar(Plano p) {
        var chave = new GeneratedKeyHolder();
        semNomeRepetido(() -> db.update(c -> {
            PreparedStatement ps = c.prepareStatement("insert into plano(publico,nome,descricao,gratuito,ativo) values (?,?,?,false,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, p.publico().name());
            ps.setString(2, p.nome());
            ps.setString(3, p.descricao());
            ps.setBoolean(4, p.ativo());
            return ps;
        }, chave));
        long id = Objects.requireNonNull(chave.getKey()).longValue();
        gravarDetalhes(id, p);
        return reservarPlano(id).orElseThrow();
    }

    @Override
    public void salvar(Plano p) {
        semNomeRepetido(() -> db.update("update plano set nome=?,descricao=?,ativo=?,piloto=?,grupo=?,revisao=? where id=?",
                p.nome(), p.descricao(), p.ativo(), p.piloto(), p.grupo(), p.revisao(), p.id()));
        db.update("delete from plano_beneficio where plano_id=?", p.id());
        db.update("delete from plano_segmento where plano_id=?", p.id());
        gravarDetalhes(p.id(), p);
    }

    private void gravarDetalhes(long id, Plano p) {
        for (Beneficio b : p.beneficios().values())
            db.update("insert into plano_beneficio(plano_id,recurso,modo,limite) values (?,?,?,?)",
                    id, b.recurso().name(), b.modo().name(), b.limite());
        try {
            for (long s : p.segmentos()) db.update("insert into plano_segmento(plano_id,segmento_id) values (?,?)", id, s);
        } catch (DataIntegrityViolationException e) {
            throw new ConflitoDeAcesso("Um dos segmentos escolhidos não existe mais. Atualize a página.");
        }
    }

    @Override
    public void excluir(long plano) {
        try {
            db.update("delete from plano where id=?", plano);
        } catch (DataIntegrityViolationException e) {
            throw new ConflitoDeAcesso("O plano já foi liberado para contas e fica no histórico delas. Desative-o para impedir novas liberações.");
        }
    }

    @Override
    public Map<Long, String> segmentos() {
        var nomes = new TreeMap<Long, String>();
        db.query("select id,nome from segmento", rs -> { nomes.put(rs.getLong("id"), rs.getString("nome")); });
        return nomes;
    }

    @Override
    public Optional<String> papel(long usuario) {
        return db.query("select roles from usuarios where id=?", (rs, n) -> String.valueOf(rs.getString("roles")), usuario)
                .stream().findFirst();
    }

    @Override
    public Conta garantirConta(long usuario, Publico publico) {
        db.update("insert ignore into conta_comercial(usuario_id,publico) values (?,?)", usuario, publico.name());
        return db.queryForObject("select publico,unix_timestamp(criada_em) criada_s from conta_comercial where usuario_id=? for update",
                (rs, n) -> new Conta(usuario, Publico.valueOf(rs.getString("publico")), instante(rs, "criada_s")), usuario);
    }

    @Override
    public Map<Publico, Long> contasPorPublico() {
        var contas = new EnumMap<Publico, Long>(Publico.class);
        // Toda conta de aluno ou professor tem o gratuito, mesmo antes de ganhar a conta comercial.
        db.query("select roles,count(*) total from usuarios where roles in ('STUDENT','PROFESSOR') group by roles",
                rs -> { contas.put("STUDENT".equals(rs.getString("roles")) ? Publico.ALUNO : Publico.PROFESSOR, rs.getLong("total")); });
        return contas;
    }

    @Override
    public List<Concessao> concessoes(long usuario) {
        return db.query(CONCESSAO + " where usuario_id=? order by id desc", LINHA_CONCESSAO, usuario);
    }

    @Override
    public Map<Long, List<Concessao>> vigentes(Publico publico, Instant agora) {
        var porConta = new HashMap<Long, List<Concessao>>();
        db.query(CONCESSAO + """
                where revogada_em is null and inicio <= from_unixtime(?) and (fim is null or fim > from_unixtime(?))
                  and usuario_id in (select usuario_id from conta_comercial where publico=?)
                """, LINHA_CONCESSAO, segundos(agora), segundos(agora), publico.name())
                .forEach(c -> porConta.computeIfAbsent(c.conta(), k -> new ArrayList<>()).add(c));
        return porConta;
    }

    @Override
    public long conceder(Concessao c) {
        var chave = new GeneratedKeyHolder();
        db.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    insert into concessao_acesso(usuario_id,plano_id,tipo,motivo,inicio,fim,autor)
                    values (?,?,?,?,from_unixtime(?),from_unixtime(?),?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, c.conta());
            ps.setLong(2, c.plano());
            ps.setString(3, c.tipo().name());
            ps.setString(4, c.motivo());
            ps.setBigDecimal(5, segundos(c.inicio()));
            ps.setBigDecimal(6, c.fim() == null ? null : segundos(c.fim()));
            ps.setObject(7, c.autor());
            return ps;
        }, chave);
        return Objects.requireNonNull(chave.getKey()).longValue();
    }

    @Override
    public void revogar(long concessao, Instant em, long autor, String motivo) {
        db.update("update concessao_acesso set revogada_em=from_unixtime(?),revogada_por=?,motivo_revogacao=? where id=?",
                segundos(em), autor, motivo, concessao);
    }

    @Override
    public void registrar(Alvo alvo, long id, long autor, String acao, String anterior, String posterior) {
        db.update("insert into acesso_historico(alvo,alvo_id,autor,acao,anterior,posterior) values (?,?,?,?,?,?)",
                alvo.name(), id, autor, acao, corte(anterior), corte(posterior));
    }

    @Override
    public List<Evento> historico(Alvo alvo, long id, int limite) {
        return db.query("""
                select autor,acao,anterior,posterior,unix_timestamp(criado_em) criado_s from acesso_historico
                where alvo=? and alvo_id=? order by id desc limit ?
                """, (rs, n) -> new Evento(rs.getLong("autor"), rs.getString("acao"), rs.getString("anterior"),
                rs.getString("posterior"), instante(rs, "criado_s")), alvo.name(), id, limite);
    }

    private static String corte(String texto) {
        return texto.length() <= 1000 ? texto : texto.substring(0, 999) + "…";
    }

    private static String texto(ResultSet rs, String coluna) {
        try {
            return rs.getString(coluna);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    static BigDecimal segundos(Instant instante) {
        return BigDecimal.valueOf(instante.getEpochSecond()).add(BigDecimal.valueOf(instante.getNano() / 1000, 6));
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        BigDecimal s = rs.getBigDecimal(coluna);
        return s == null ? null : Instant.ofEpochSecond(0, s.movePointRight(9).longValue());
    }

    private static void semNomeRepetido(Runnable gravacao) {
        try {
            gravacao.run();
        } catch (DuplicateKeyException e) {
            throw new ConflitoDeAcesso("Já existe um plano com esse nome para este público.");
        }
    }
}
