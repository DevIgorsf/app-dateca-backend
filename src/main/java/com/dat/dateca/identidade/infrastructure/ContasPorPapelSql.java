package com.dat.dateca.identidade.infrastructure;

import com.dat.dateca.identidade.contracts.ContasPorPapel;
import com.dat.dateca.identidade.contracts.Papel;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
class ContasPorPapelSql implements ContasPorPapel {
    private final JdbcTemplate db;

    @Override
    public List<Long> contas(Papel papel) {
        return db.queryForList("select id from usuarios where roles = ? order by id", Long.class, papel.name());
    }
}
