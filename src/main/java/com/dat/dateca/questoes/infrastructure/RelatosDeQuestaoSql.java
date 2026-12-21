package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.questoes.contracts.RelatosDeQuestao;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
class RelatosDeQuestaoSql implements RelatosDeQuestao {
    private static final String CONSULTA =
            "select id,questao,rodada,estado,usuario_id,descricao from questao_revisao where id=?";
    private final JdbcTemplate db;

    @Override
    public Optional<Relato> relato(long id) {
        return ler(CONSULTA, id).stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Relato travar(long id) {
        return ler(CONSULTA + " for update", id).getFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void concluir(long id, boolean descartado, String parecer) {
        db.update("update questao_revisao set estado=?,parecer=? where id=?",
                descartado ? "DESCARTADA" : "RESOLVIDA", parecer, id);
    }

    private List<Relato> ler(String sql, long id) {
        return db.query(sql, (rs, n) -> new Relato(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getString(4),
                rs.getLong(5), rs.getString(6)), id);
    }
}
