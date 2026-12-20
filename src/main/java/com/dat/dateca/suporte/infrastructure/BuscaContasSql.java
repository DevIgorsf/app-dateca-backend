package com.dat.dateca.suporte.infrastructure;

import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.suporte.application.BuscaContas;
import com.dat.dateca.suporte.application.FichaConta.Conta;
import com.dat.dateca.suporte.application.FichaConta.Situacao;
import com.dat.dateca.suporte.domain.Atendimento;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Projeção temporária. Ver docs/arquitetura/modulos.md, Leitura temporária. */
@Repository
@RequiredArgsConstructor
class BuscaContasSql implements BuscaContas {
    private static final String BASE = """
        select u.id,u.roles,u.login,u.revisao_acesso,u.convite_pendente,
               case when u.bloqueado then 'BLOQUEADA' when u.convite_pendente then 'PENDENTE' else 'ATIVA' end situacao,
               case when u.roles='STUDENT' then s.email else p.email end email,
               case when u.roles='STUDENT' and p.id is null then s.registration_number
                    when u.roles='PROFESSOR' and s.id is null then p.registration_number end matricula
        from usuarios u left join student s on s.usuario_id=u.id left join professors p on p.usuario_id=u.id
        where u.roles in ('STUDENT','PROFESSOR')
        """;

    private final JdbcTemplate db;

    private List<Conta> consultar(String filtro, Object... parametros) {
        return db.query("select * from (" + BASE + ") contas " + filtro, (rs, n) -> {
            String matricula = rs.getString("matricula");
            boolean ok = matricula != null && matricula.equals(rs.getString("login"));
            return new Conta(rs.getLong("id"), Papel.valueOf(rs.getString("roles")),
                    matricula == null ? null : "•••" + matricula.substring(Math.max(0, matricula.length() - 4)),
                    Atendimento.mascarar(rs.getString("email")), Situacao.valueOf(rs.getString("situacao")),
                    ok, rs.getBoolean("convite_pendente"), rs.getLong("revisao_acesso"));
        }, parametros);
    }

    @Override
    public List<Conta> buscar(String termo, Papel perfil, Situacao situacao, int pagina) {
        String p = perfil == null ? null : perfil.name();
        String s = situacao == null ? null : situacao.name();
        return consultar("""
            where (?='' or cast(id as char)=? or cast(matricula as char)=? or email=?)
              and (? is null or roles=?) and (? is null or situacao=?)
            order by id desc limit ? offset ?
            """, termo, termo, termo, termo, p, p, s, s, POR_PAGINA + 1, pagina * POR_PAGINA);
    }

    @Override
    public Optional<Conta> porId(long id) {
        return consultar("where id=?", id).stream().findFirst();
    }
}
