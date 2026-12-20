package com.dat.dateca.auditoria.infrastructure;

import com.dat.dateca.auditoria.contracts.EventoRegistrado;
import com.dat.dateca.auditoria.contracts.EventoSuporte;
import com.dat.dateca.auditoria.contracts.HistoricoSuporte;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
class HistoricoSuporteJdbc implements HistoricoSuporte {
    private final JdbcTemplate db;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(EventoSuporte e) {
        db.update("""
            insert into suporte_historico(alvo,autor,acao,motivo,anterior,posterior,correlacao)
            values(?,?,?,?,?,?,?)
            """, e.alvo(), e.autor(), e.acao(), e.motivo(), e.anterior(), e.posterior(), e.correlacao());
    }

    @Override
    public List<EventoRegistrado> recentes(long alvo, int limite) {
        return db.query("select * from suporte_historico where alvo=? order by id desc limit ?",
                (rs, n) -> new EventoRegistrado(new EventoSuporte(rs.getLong("alvo"), rs.getLong("autor"),
                        rs.getString("acao"), rs.getString("motivo"), rs.getString("anterior"),
                        rs.getString("posterior"), rs.getString("correlacao")),
                        rs.getTimestamp("criado_em").toInstant()), alvo, limite);
    }

    @Override
    public Optional<String> motivoDoUltimoBloqueio(long alvo) {
        return db.queryForList("""
            select motivo from suporte_historico where alvo=? and acao='BLOQUEAR' order by id desc limit 1
            """, String.class, alvo).stream().findFirst();
    }
}
