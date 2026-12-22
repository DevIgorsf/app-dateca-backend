package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.questoes.application.GestaoDeSegmentos.Evento;
import com.dat.dateca.questoes.application.RegistroSegmentos;
import com.dat.dateca.questoes.domain.ConflitoDeSegmento;
import com.dat.dateca.questoes.domain.Segmento;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
class RegistroSegmentosSql implements RegistroSegmentos {
    private static final RowMapper<Segmento> LINHA = (rs, n) -> new Segmento(rs.getLong("id"), rs.getString("nome"),
            rs.getString("descricao"), rs.getInt("ordem"), Segmento.Situacao.valueOf(rs.getString("situacao")),
            rs.getLong("revisao"));

    private final JdbcTemplate db;

    @Override
    public List<Segmento> todos() {
        return db.query("select * from segmento order by ordem, nome", LINHA);
    }

    @Override
    public Optional<Segmento> reservar(long id) {
        return db.query("select * from segmento where id=? for update", LINHA, id).stream().findFirst();
    }

    @Override
    public Segmento criar(Segmento s) {
        semNomeRepetido(() -> db.update("insert into segmento(nome,descricao,ordem,situacao) values (?,?,?,?)",
                s.nome(), s.descricao(), s.ordem(), s.situacao().name()));
        return db.queryForObject("select * from segmento where nome=?", LINHA, s.nome());
    }

    @Override
    public void salvar(Segmento s) {
        semNomeRepetido(() -> db.update("update segmento set nome=?,descricao=?,ordem=?,situacao=?,revisao=? where id=?",
                s.nome(), s.descricao(), s.ordem(), s.situacao().name(), s.revisao(), s.id()));
    }

    @Override
    public void excluir(long id) {
        try {
            db.update("delete from segmento where id=?", id);
        } catch (DataIntegrityViolationException e) {
            throw new ConflitoDeSegmento("O segmento tem conteúdo, planos ou contratos vinculados. Para encerrar o uso, mude a situação para inativo.");
        }
    }

    @Override
    public void registrar(long segmento, long autor, String acao, String anterior, String posterior) {
        db.update("insert into segmento_historico(segmento_id,autor,acao,anterior,posterior) values (?,?,?,?,?)",
                segmento, autor, acao, anterior, posterior);
    }

    @Override
    public List<Evento> historico(long segmento, int limite) {
        // unix_timestamp não depende do fuso da API nem do banco.
        return db.query("select *, unix_timestamp(criado_em) segundos from segmento_historico where segmento_id=? order by id desc limit ?",
                (rs, n) -> new Evento(rs.getLong("autor"), rs.getString("acao"), rs.getString("anterior"),
                        rs.getString("posterior"), Instant.ofEpochMilli(rs.getBigDecimal("segundos").movePointRight(3).longValue())), segmento, limite);
    }

    private static void semNomeRepetido(Runnable gravacao) {
        try {
            gravacao.run();
        } catch (DuplicateKeyException e) {
            throw new ConflitoDeSegmento("Já existe um segmento com esse nome.");
        }
    }
}
