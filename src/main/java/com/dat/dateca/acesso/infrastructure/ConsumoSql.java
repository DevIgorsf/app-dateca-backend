package com.dat.dateca.acesso.infrastructure;

import com.dat.dateca.acesso.application.ConsumoDeRecursos;
import com.dat.dateca.acesso.domain.Recurso;
import com.dat.dateca.infra.config.ClockConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

/**
 * Leitura dos registros de outros módulos, as mesmas operações do inventário B0 (scripts/inventario_contas.sql).
 * Cada coluna é comparada no formato em que é gravada: simulado.criado_em em UTC, prova.criada_em no fuso da API e
 * desempenho_questao.dia no fuso dos alunos.
 */
@Repository
@RequiredArgsConstructor
class ConsumoSql implements ConsumoDeRecursos {
    private final JdbcTemplate db;

    private record Consulta(String sql, Object desde) {}

    private static Consulta consulta(Recurso recurso, Instant inicio) {
        Instant desde = inicio == null ? Instant.EPOCH : inicio;
        return switch (recurso) {
            case SIMULADO -> new Consulta("""
                    select s.usuario_id conta, count(*) total from simulado e join student s on s.id=e.student_id
                    where e.criado_em >= ? and s.usuario_id is not null and (? is null or s.usuario_id=?) group by s.usuario_id
                    """, LocalDateTime.ofInstant(desde, ZoneOffset.UTC));
            case QUIZ, REVISAO -> new Consulta("""
                    select s.usuario_id conta, count(*) total from desempenho_questao e join student s on s.id=e.student_id
                    where e.fonte='%s' and e.dia >= ? and s.usuario_id is not null and (? is null or s.usuario_id=?)
                    group by s.usuario_id
                    """.formatted(recurso == Recurso.QUIZ ? "QUIZ" : "REVISAO"), desde.atZone(ClockConfig.FUSO).toLocalDate());
            // Corrigir uma prova cria outra versão, que não conta como prova nova.
            case PROVA_COLEGAS -> new Consulta("""
                    select s.usuario_id conta, count(*) total from prova e join student s on s.id=e.criador_id
                    where e.usuario_importador_id is null and e.versao_anterior_id is null and e.criada_em >= ?
                      and s.usuario_id is not null and (? is null or s.usuario_id=?) group by s.usuario_id
                    """, LocalDateTime.ofInstant(desde, ZoneId.systemDefault()));
            case PROVA_TURMA -> new Consulta("""
                    select e.usuario_importador_id conta, count(*) total from prova e
                    where e.usuario_importador_id is not null and e.embaralhar_alternativas is not null
                      and e.versao_anterior_id is null and e.criada_em >= ? and (? is null or e.usuario_importador_id=?)
                    group by e.usuario_importador_id
                    """, LocalDateTime.ofInstant(desde, ZoneId.systemDefault()));
            case TURMA -> new Consulta("""
                    select e.docente_id conta, count(*) total from turma e
                    where e.criada_em >= ? and (? is null or e.docente_id=?) group by e.docente_id
                    """, LocalDateTime.ofInstant(desde, ZoneOffset.UTC));
        };
    }

    @Override
    public long da(long usuario, Recurso recurso, Instant inicio) {
        var c = consulta(recurso, inicio);
        return db.query(c.sql(), (rs, n) -> rs.getLong("total"), c.desde(), usuario, usuario).stream().findFirst().orElse(0L);
    }

    @Override
    public Map<Long, Long> porConta(Recurso recurso, Instant inicio) {
        var c = consulta(recurso, inicio);
        var total = new HashMap<Long, Long>();
        db.query(c.sql(), rs -> { total.put(rs.getLong("conta"), rs.getLong("total")); }, c.desde(), null, null);
        return total;
    }
}
