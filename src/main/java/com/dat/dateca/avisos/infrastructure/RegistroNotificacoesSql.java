package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.application.RegistroNotificacoes;
import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.MensagemPush;
import com.dat.dateca.avisos.domain.Notificacao;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@code INSERT IGNORE} com as chaves únicas (destinatario_id, chave_dedup) e (conta_id, chave_dedup): a repetição é
 * descartada sem erro e sem derrubar a transação, inclusive quando duas instâncias gravam a mesma notificação.
 */
@Component
@RequiredArgsConstructor
class RegistroNotificacoesSql implements RegistroNotificacoes {
    private static final String COLUNAS = "id, tipo, titulo, mensagem, link, criada_em, lida_em";
    private static final RowMapper<Notificacao> LINHA = (r, i) -> new Notificacao(r.getLong(1),
            Categoria.valueOf(r.getString(2)), r.getString(3), r.getString(4), r.getString(5),
            r.getTimestamp(6).toInstant(), instante(r.getTimestamp(7)));

    private final JdbcTemplate db;

    @Override
    public int gravar(Destinatario destinatario, Notificacao.Nova n, boolean push, Instant agora) {
        String sql = """
                insert ignore into notificacao (destinatario_id, conta_id, tipo, titulo, mensagem, link, chave_dedup,
                    criada_em, push_pendente)
                values (%s, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        return switch (destinatario) {
            case Destinatario.Aluno a -> db.update(sql.formatted("uuid_to_bin(?)"), a.id().toString(), null,
                    n.categoria().name(), n.titulo(), n.mensagem(), n.link(), n.chave(), Timestamp.from(agora), push);
            case Destinatario.Conta c -> db.update(sql.formatted("?"), null, c.id(),
                    n.categoria().name(), n.titulo(), n.mensagem(), n.link(), n.chave(), Timestamp.from(agora), push);
        };
    }

    @Override
    public int gravarParaTodosOsAlunos(UUID exceto, Notificacao.Nova n, boolean push, boolean respeitarSilencio,
                                       Instant agora) {
        String silencio = respeitarSilencio
                ? "and not exists (select 1 from aviso_silenciado x where x.aluno_id = s.id and x.categoria = ?)" : "";
        String sql = """
                insert ignore into notificacao (destinatario_id, tipo, titulo, mensagem, link, chave_dedup, criada_em,
                    push_pendente)
                select s.id, ?, ?, ?, ?, ?, ?, ? from student s
                where (? is null or s.id <> uuid_to_bin(?)) %s
                """.formatted(silencio);
        String fora = exceto == null ? null : exceto.toString();
        Object[] base = {n.categoria().name(), n.titulo(), n.mensagem(), n.link(), n.chave(), Timestamp.from(agora), push,
                fora, fora};
        if (!respeitarSilencio) return db.update(sql, base);
        Object[] comSilencio = java.util.Arrays.copyOf(base, base.length + 1);
        comSilencio[base.length] = n.categoria().name();
        return db.update(sql, comSilencio);
    }

    @Override
    public List<Notificacao> listar(Destinatario destinatario, int limite) {
        var filtro = Filtro.de(destinatario);
        return db.query("select " + COLUNAS + " from notificacao where " + filtro.condicao
                + " order by criada_em desc, id desc limit ?", LINHA, filtro.valor, limite);
    }

    @Override
    public long naoLidas(Destinatario destinatario) {
        var filtro = Filtro.de(destinatario);
        Long total = db.queryForObject("select count(*) from notificacao where " + filtro.condicao + " and lida_em is null",
                Long.class, filtro.valor);
        return total == null ? 0 : total;
    }

    @Override
    public int marcarLida(Destinatario destinatario, long id, Instant agora) {
        var filtro = Filtro.de(destinatario);
        return db.update("update notificacao set lida_em = ? where id = ? and " + filtro.condicao + " and lida_em is null",
                Timestamp.from(agora), id, filtro.valor);
    }

    @Override
    public int marcarTodasLidas(Destinatario destinatario, Instant agora) {
        var filtro = Filtro.de(destinatario);
        return db.update("update notificacao set lida_em = ? where " + filtro.condicao + " and lida_em is null",
                Timestamp.from(agora), filtro.valor);
    }

    @Override
    public int apagarAntigas(Instant lidasAntesDe, Instant naoLidasAntesDe) {
        return db.update("""
                delete from notificacao
                where (lida_em is not null and criada_em < ?) or (lida_em is null and criada_em < ?)
                """, Timestamp.from(lidasAntesDe), Timestamp.from(naoLidasAntesDe));
    }

    @Override
    @Transactional
    public List<MensagemPush> retirarPushPendentes(Instant desde, int limite) {
        db.update("update notificacao set push_pendente = false where push_pendente and criada_em < ?",
                Timestamp.from(desde));
        var lote = db.query("""
                select id, bin_to_uuid(destinatario_id), tipo, titulo, mensagem, link, chave_dedup from notificacao
                where push_pendente and destinatario_id is not null
                order by id limit ? for update skip locked
                """, (r, i) -> new MensagemPush(r.getLong(1), UUID.fromString(r.getString(2)),
                Categoria.valueOf(r.getString(3)), r.getString(4), r.getString(5), r.getString(6), r.getString(7)), limite);
        if (!lote.isEmpty())
            db.update("update notificacao set push_pendente = false where id in ("
                    + String.join(",", lote.stream().map(m -> "?").toList()) + ")",
                    lote.stream().map(m -> (Object) m.notificacao()).toArray());
        return lote;
    }

    private record Filtro(String condicao, Object valor) {
        static Filtro de(Destinatario destinatario) {
            return switch (destinatario) {
                case Destinatario.Aluno a -> new Filtro("destinatario_id = uuid_to_bin(?)", a.id().toString());
                case Destinatario.Conta c -> new Filtro("conta_id = ?", c.id());
            };
        }
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }
}
