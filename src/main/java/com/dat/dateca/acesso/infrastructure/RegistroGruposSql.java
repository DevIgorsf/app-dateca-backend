package com.dat.dateca.acesso.infrastructure;

import com.dat.dateca.acesso.application.RegistroGrupos;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import com.dat.dateca.acesso.domain.Grupo;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.dat.dateca.acesso.infrastructure.RegistroAcessosSql.segundos;

@Repository
@RequiredArgsConstructor
class RegistroGruposSql implements RegistroGrupos {
    private final JdbcTemplate db;

    @Override
    public Optional<Grupo> grupo(long titular) {
        return carregar("select titular_id,codigo from grupo_acesso where titular_id=?", titular);
    }

    @Override
    public Optional<Grupo> reservar(long titular) {
        return carregar("select titular_id,codigo from grupo_acesso where titular_id=? for update", titular);
    }

    @Override
    public Optional<Grupo> reservarPeloCodigo(String codigo) {
        return carregar("select titular_id,codigo from grupo_acesso where codigo=? for update", codigo);
    }

    private Optional<Grupo> carregar(String consulta, Object parametro) {
        record Linha(long titular, String codigo) {}
        return db.query(consulta, (rs, n) -> new Linha(rs.getLong("titular_id"), rs.getString("codigo")), parametro)
                .stream().findFirst().map(l -> new Grupo(l.titular(), l.codigo(), db.query("""
                        select conta_id,unix_timestamp(entrou_em) entrou_s from grupo_membro where titular_id=? order by entrou_em,conta_id
                        """, (rs, n) -> new Grupo.Membro(rs.getLong("conta_id"), instante(rs.getBigDecimal("entrou_s"))), l.titular())));
    }

    @Override
    public Optional<Long> titularDe(long membro) {
        return db.queryForList("select titular_id from grupo_membro where conta_id=?", Long.class, membro).stream().findFirst();
    }

    @Override
    public boolean criar(long titular, String codigo) {
        // O código repetido e o grupo já criado ignoram a linha; quem chama confere qual dos dois aconteceu.
        return db.update("insert ignore into grupo_acesso(titular_id,codigo) values (?,?)", titular, codigo) == 1;
    }

    @Override
    public boolean trocarCodigo(long titular, String codigo) {
        try {
            return db.update("update grupo_acesso set codigo=? where titular_id=?", codigo, titular) == 1;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    @Override
    public void salvarMembros(Grupo grupo) {
        var contas = grupo.membros().stream().map(m -> String.valueOf(m.conta())).collect(Collectors.joining(","));
        if (contas.isEmpty()) db.update("delete from grupo_membro where titular_id=?", grupo.titular());
        else db.update("delete from grupo_membro where titular_id=? and conta_id not in (" + contas + ")", grupo.titular());
        for (Grupo.Membro m : grupo.membros()) {
            var atual = titularDe(m.conta());
            if (atual.isPresent() && atual.get() == grupo.titular()) continue;
            try {
                if (atual.isPresent()) throw new DuplicateKeyException("grupo_membro");
                db.update("insert into grupo_membro(conta_id,titular_id,entrou_em) values (?,?,from_unixtime(?))",
                        m.conta(), grupo.titular(), segundos(m.entrouEm()));
            } catch (DuplicateKeyException e) {
                // A conta é membro de um só grupo: outra requisição a colocou em outro.
                throw new ConflitoDeAcesso("Você acabou de entrar em outro grupo. Atualize a página.");
            }
        }
    }

    @Override
    public void excluir(long titular) {
        db.update("delete from grupo_acesso where titular_id=?", titular);
    }

    private static Instant instante(BigDecimal s) {
        return s == null ? null : Instant.ofEpochSecond(0, s.movePointRight(9).longValue());
    }
}
