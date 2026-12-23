package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.application.RegistroInscricoes;
import com.dat.dateca.avisos.domain.InscricaoPush;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroInscricoesSql implements RegistroInscricoes {
    private final JdbcTemplate db;

    @Override
    public void inscrever(UUID aluno, InscricaoPush inscricao, Instant agora) {
        db.update("""
                insert into inscricao_push (aluno_id, endpoint, p256dh, auth, criada_em) values (uuid_to_bin(?), ?, ?, ?, ?) as novo
                on duplicate key update aluno_id = novo.aluno_id, p256dh = novo.p256dh, auth = novo.auth,
                    criada_em = novo.criada_em
                """, aluno.toString(), inscricao.endpoint(), inscricao.p256dh(), inscricao.auth(), Timestamp.from(agora));
    }

    @Override
    public void limitar(UUID aluno, int manter) {
        var antigas = db.queryForList("""
                select id from inscricao_push where aluno_id = uuid_to_bin(?) order by criada_em desc, id desc
                limit 1000 offset ?
                """, Long.class, aluno.toString(), manter);
        for (Long id : antigas) db.update("delete from inscricao_push where id = ?", id);
    }

    @Override
    public void cancelar(UUID aluno, String endpoint) {
        db.update("delete from inscricao_push where aluno_id = uuid_to_bin(?) and endpoint = ?", aluno.toString(), endpoint);
    }

    @Override
    public void remover(String endpoint) {
        db.update("delete from inscricao_push where endpoint = ?", endpoint);
    }

    @Override
    public List<InscricaoPush> doAluno(UUID aluno) {
        return db.query("select endpoint, p256dh, auth from inscricao_push where aluno_id = uuid_to_bin(?) order by id",
                (r, i) -> new InscricaoPush(r.getString(1), r.getString(2), r.getString(3)), aluno.toString());
    }
}
