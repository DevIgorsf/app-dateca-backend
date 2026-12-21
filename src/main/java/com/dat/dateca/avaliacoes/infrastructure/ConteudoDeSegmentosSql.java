package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.questoes.contracts.ConteudoDeSegmentos;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

/** Conta a versão atual das provas importadas. Provas montadas repetem questões que já estão no banco. */
@Repository
@RequiredArgsConstructor
class ConteudoDeSegmentosSql implements ConteudoDeSegmentos {
    private final JdbcTemplate db;

    @Override
    public Map<Long, Conteudo> porSegmento() {
        var conteudo = new HashMap<Long, Conteudo>();
        db.query("""
                select p.segmento_id, count(distinct p.id), count(q.id)
                from prova p left join prova_questao q on q.prova_id=p.id
                where p.usuario_importador_id is not null and p.embaralhar_alternativas is null and p.proxima_versao_id is null
                group by p.segmento_id
                """, rs -> {
            conteudo.put(rs.getLong(1), new Conteudo(rs.getLong(2), rs.getLong(3)));
        });
        return conteudo;
    }
}
