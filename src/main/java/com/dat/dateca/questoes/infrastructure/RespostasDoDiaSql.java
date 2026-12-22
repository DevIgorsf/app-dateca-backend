package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.questoes.application.RespostasDoDia;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class RespostasDoDiaSql implements RespostasDoDia {
    private final JdbcTemplate db;

    @Override
    public Optional<Resposta> doDia(UUID aluno, LocalDate dia) {
        return db.query("""
                        select bin_to_uuid(prova_questao_id), alternativa, acertou from questao_do_dia_resposta
                        where student_id = uuid_to_bin(?) and dia = ?
                        """, (r, i) -> new Resposta(UUID.fromString(r.getString(1)), r.getString(2).charAt(0),
                        r.getBoolean(3)), aluno.toString(), dia)
                .stream().findFirst();
    }

    @Override
    public boolean registrar(UUID aluno, LocalDate dia, Resposta resposta, LocalDateTime em) {
        try {
            db.update("""
                    insert into questao_do_dia_resposta
                        (student_id, dia, prova_questao_id, alternativa, acertou, respondida_em)
                    values (uuid_to_bin(?), ?, uuid_to_bin(?), ?, ?, ?)
                    """, aluno.toString(), dia, resposta.questao().toString(), String.valueOf(resposta.alternativa()),
                    resposta.acertou(), em);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}
