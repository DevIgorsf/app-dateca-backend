package com.dat.dateca.acesso.infrastructure;

import com.dat.dateca.acesso.application.RegistroPiloto;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Uso lido nos registros de outros módulos, como em ConsumoSql: desempenho_questao.dia no fuso dos alunos,
 * simulado.criado_em em UTC e questao_revisao.criada_em no relógio do banco, também em UTC.
 */
@Repository
@RequiredArgsConstructor
class RegistroPilotoSql implements RegistroPiloto {
    private static final String RESPOSTA = """
        select r.usuario_id,r.faixa_id,f.rotulo,r.comentario,unix_timestamp(r.respondida_em) respondida_s
        from pesquisa_resposta r left join pesquisa_faixa f on f.id=r.faixa_id
        """;

    private final JdbcTemplate db;

    @Override
    public List<Participacao> participacoes(Instant agora) {
        var segundos = RegistroAcessosSql.segundos(agora);
        return db.query("""
                select c.usuario_id,p.id,p.nome,unix_timestamp(c.inicio) inicio_s,unix_timestamp(c.fim) fim_s
                from concessao_acesso c join plano p on p.id=c.plano_id
                where p.piloto and c.tipo='MANUAL' and c.revogada_em is null
                  and c.inicio <= from_unixtime(?) and (c.fim is null or c.fim > from_unixtime(?))
                """, (rs, n) -> new Participacao(rs.getLong("usuario_id"), rs.getLong("id"), rs.getString("nome"),
                instante(rs, "inicio_s"), instante(rs, "fim_s")), segundos, segundos);
    }

    @Override
    public Uso uso(long usuario, LocalDate desde, LocalDate ultimaSemana) {
        var estudo = db.queryForMap("""
                select count(*) questoes, count(distinct e.dia) dias, coalesce(sum(e.dia >= ?),0) semana, max(e.dia) ultimo
                from desempenho_questao e join student s on s.id=e.student_id
                where s.usuario_id=? and e.dia >= ?
                """, ultimaSemana, usuario, desde);
        LocalDateTime inicio = desde.atStartOfDay(com.dat.dateca.infra.config.ClockConfig.FUSO).toInstant()
                .atOffset(ZoneOffset.UTC).toLocalDateTime();
        Long simulados = db.queryForObject("""
                select count(*) from simulado e join student s on s.id=e.student_id where s.usuario_id=? and e.criado_em >= ?
                """, Long.class, usuario, inicio);
        Long relatos = db.queryForObject("select count(*) from questao_revisao r where r.usuario_id=? and r.criada_em >= ?",
                Long.class, usuario, inicio);
        Object ultimo = estudo.get("ultimo");
        return new Uso(numero(estudo.get("dias")), numero(estudo.get("semana")) > 0, numero(estudo.get("questoes")),
                simulados == null ? 0 : simulados, relatos == null ? 0 : relatos,
                ultimo == null ? null : ultimo instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) ultimo);
    }

    @Override
    public List<Faixa> faixas() {
        return db.query("select id,ordem,rotulo from pesquisa_faixa order by ordem",
                (rs, n) -> new Faixa(rs.getLong("id"), rs.getInt("ordem"), rs.getString("rotulo")));
    }

    @Override
    public void substituirFaixas(List<String> rotulos) {
        // Trava a tabela de respostas, para uma resposta não chegar entre a conferência e a troca.
        Long respostas = db.queryForObject("select count(*) from pesquisa_resposta for update", Long.class);
        if (respostas != null && respostas > 0)
            throw new ConflitoDeAcesso("A pesquisa já tem respostas. Mudar as faixas agora misturaria resultados.");
        db.update("delete from pesquisa_faixa");
        for (int i = 0; i < rotulos.size(); i++)
            db.update("insert into pesquisa_faixa(ordem,rotulo) values (?,?)", i + 1, rotulos.get(i));
    }

    @Override
    public Optional<Resposta> resposta(long usuario) {
        return db.query(RESPOSTA + " where r.usuario_id=?", this::linhaResposta, usuario).stream().findFirst();
    }

    @Override
    public List<Resposta> respostas() {
        return db.query(RESPOSTA, this::linhaResposta);
    }

    @Override
    public boolean responder(long usuario, long plano, Long faixa, String comentario) {
        return db.update("insert ignore into pesquisa_resposta(usuario_id,plano_id,faixa_id,comentario) values (?,?,?,?)",
                usuario, plano, faixa, comentario) == 1;
    }

    private Resposta linhaResposta(ResultSet rs, int n) throws SQLException {
        return new Resposta(rs.getLong("usuario_id"), rs.getObject("faixa_id", Long.class), rs.getString("rotulo"),
                rs.getString("comentario"), instante(rs, "respondida_s"));
    }

    private static long numero(Object valor) {
        return valor == null ? 0 : ((Number) valor).longValue();
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        BigDecimal s = rs.getBigDecimal(coluna);
        return s == null ? null : Instant.ofEpochSecond(0, s.movePointRight(9).longValue());
    }
}
