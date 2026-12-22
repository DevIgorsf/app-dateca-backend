package com.dat.dateca.gamificacao.infrastructure;

import com.dat.dateca.gamificacao.application.MetasDasTurmas;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class MetasDasTurmasSql implements MetasDasTurmas {
    private final JdbcTemplate db;

    @Override
    public Optional<Integer> questoes(UUID turma) {
        return db.queryForList("select questoes from meta_turma where turma_id = ?", Integer.class, turma.toString())
                .stream().findFirst();
    }

    @Override
    public void definir(UUID turma, int questoes, long autor, LocalDateTime em) {
        db.update("""
                insert into meta_turma (turma_id, questoes, definida_por, definida_em) values (?, ?, ?, ?) as nova
                on duplicate key update questoes = nova.questoes, definida_por = nova.definida_por,
                    definida_em = nova.definida_em
                """, turma.toString(), questoes, autor, em);
    }
}
