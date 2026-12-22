package com.dat.dateca.gamificacao.infrastructure;

import com.dat.dateca.gamificacao.application.RegistroDuelos;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroDuelosSql implements RegistroDuelos {
    private static final String CAMPOS = "bin_to_uuid(id) id, bin_to_uuid(desafiante) desafiante, "
            + "bin_to_uuid(desafiado) desafiado, questoes, situacao, criado_em, convite_ate, inicio, fim";
    private static final RowMapper<Duelo> MAPA = (r, i) -> new Duelo(UUID.fromString(r.getString("id")),
            UUID.fromString(r.getString("desafiante")), UUID.fromString(r.getString("desafiado")), r.getInt("questoes"),
            Situacao.valueOf(r.getString("situacao")), r.getObject("criado_em", LocalDateTime.class),
            r.getObject("convite_ate", LocalDateTime.class), r.getObject("inicio", LocalDateTime.class),
            r.getObject("fim", LocalDateTime.class));
    private static final String DO_ALUNO = "(desafiante = uuid_to_bin(?) or desafiado = uuid_to_bin(?))";

    private final JdbcTemplate db;

    @Override
    public void criar(Duelo d, List<UUID> questoes) {
        db.update("insert into duelo (id, desafiante, desafiado, questoes, situacao, criado_em, convite_ate) "
                        + "values (uuid_to_bin(?), uuid_to_bin(?), uuid_to_bin(?), ?, ?, ?, ?)",
                d.id().toString(), d.desafiante().toString(), d.desafiado().toString(), d.questoes(),
                d.situacao().name(), d.criadoEm(), d.conviteAte());
        for (int i = 0; i < questoes.size(); i++) {
            db.update("insert into duelo_questao (duelo_id, ordem, questao_id) values (uuid_to_bin(?), ?, uuid_to_bin(?))",
                    d.id().toString(), i, questoes.get(i).toString());
        }
    }

    @Override
    public Optional<Duelo> travar(UUID id) {
        return db.query("select " + CAMPOS + " from duelo where id = uuid_to_bin(?) for update", MAPA, id.toString())
                .stream().findFirst();
    }

    @Override
    public boolean reservar(UUID duelo, Collection<UUID> alunos) {
        int reservados = 0;
        for (UUID aluno : alunos) {
            reservados += db.update("insert ignore into duelo_aberto (student_id, duelo_id) values (uuid_to_bin(?), "
                    + "uuid_to_bin(?))", aluno.toString(), duelo.toString());
        }
        return reservados == alunos.size();
    }

    @Override
    public List<Duelo> semFim(UUID aluno) {
        return db.query("select " + CAMPOS + " from duelo where " + DO_ALUNO
                        + " and fim is null and situacao in ('CONVIDADO', 'ACEITO') order by criado_em desc",
                MAPA, aluno.toString(), aluno.toString());
    }

    @Override
    public Optional<Duelo> terminadoDesde(UUID aluno, LocalDateTime desde) {
        return db.query("select " + CAMPOS + " from duelo where " + DO_ALUNO + " and fim >= ? order by criado_em desc limit 1",
                MAPA, aluno.toString(), aluno.toString(), desde).stream().findFirst();
    }

    @Override
    public void aceitar(UUID id, LocalDateTime inicio) {
        db.update("update duelo set situacao = 'ACEITO', inicio = ? where id = uuid_to_bin(?)", inicio, id.toString());
    }

    @Override
    public void terminar(UUID id, Situacao situacao, LocalDateTime fim) {
        db.update("update duelo set situacao = ?, fim = ? where id = uuid_to_bin(?)", situacao.name(), fim,
                id.toString());
        db.update("delete from duelo_aberto where duelo_id = uuid_to_bin(?)", id.toString());
    }

    @Override
    public List<UUID> questoes(UUID duelo) {
        return db.query("select bin_to_uuid(questao_id) q from duelo_questao where duelo_id = uuid_to_bin(?) order by ordem",
                (r, i) -> UUID.fromString(r.getString("q")), duelo.toString());
    }

    @Override
    public List<Resposta> respostas(UUID duelo) {
        return db.query("select bin_to_uuid(student_id) aluno, ordem, alternativa, acertou, pontos, respondida_em "
                        + "from duelo_resposta where duelo_id = uuid_to_bin(?) order by respondida_em",
                (r, i) -> new Resposta(UUID.fromString(r.getString("aluno")), r.getInt("ordem"),
                        r.getString("alternativa").charAt(0), r.getBoolean("acertou"), r.getInt("pontos"),
                        r.getObject("respondida_em", LocalDateTime.class)), duelo.toString());
    }

    @Override
    public boolean responder(UUID duelo, Resposta r) {
        return db.update("insert ignore into duelo_resposta (duelo_id, student_id, ordem, alternativa, acertou, pontos, "
                        + "respondida_em) values (uuid_to_bin(?), uuid_to_bin(?), ?, ?, ?, ?, ?)",
                duelo.toString(), r.aluno().toString(), r.ordem(), String.valueOf(r.alternativa()), r.acertou(),
                r.pontos(), r.em()) > 0;
    }

    @Override
    public List<Confronto> confrontos(UUID primeiro, UUID segundo) {
        String a = primeiro.toString();
        String b = segundo.toString();
        return db.query("""
                        select coalesce(sum(case when r.student_id = uuid_to_bin(?) then r.pontos end), 0) p1,
                               coalesce(sum(case when r.student_id = uuid_to_bin(?) then r.pontos end), 0) p2
                        from duelo d left join duelo_resposta r on r.duelo_id = d.id
                        where d.situacao = 'ACEITO' and d.fim is not null
                          and ((d.desafiante = uuid_to_bin(?) and d.desafiado = uuid_to_bin(?))
                            or (d.desafiante = uuid_to_bin(?) and d.desafiado = uuid_to_bin(?)))
                        group by d.id
                        """, (r, i) -> new Confronto(r.getInt("p1"), r.getInt("p2")), a, b, a, b, b, a);
    }
}
