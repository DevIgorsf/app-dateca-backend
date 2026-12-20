package com.dat.dateca.suporte;

import com.dat.dateca.domain.user.*;
import com.dat.dateca.infra.security.SessionService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/contas")
@RequiredArgsConstructor
public class ContasController {
    private final JdbcTemplate db;
    private final EntityManager em;
    private final SessionService sessoes;

    public enum Acao { BLOQUEAR, DESBLOQUEAR, REVOGAR, CONVIDAR, RECUPERAR }
    public enum Situacao { ATIVA, BLOQUEADA, PENDENTE }
    public record Pedido(@NotNull Acao acao, @NotBlank @Size(max=300) String motivo,
                         @NotNull @AssertTrue Boolean confirmar, @NotNull Long revisao) {}
    public record Conta(long id, String perfil, String matricula, String email, Situacao situacao,
                        boolean vinculo, boolean convite, long revisao) {}
    public record Evento(long autor, String acao, String motivo, String anterior, String posterior,
                         Instant data, String correlacao) {}
    public record Ficha(Conta conta, String restricao, List<Evento> historico) {}

    private static final String BASE = """
        select u.id,u.roles,u.login,u.revisao_acesso,u.convite_pendente,
               case when u.bloqueado then 'BLOQUEADA' when u.convite_pendente then 'PENDENTE' else 'ATIVA' end situacao,
               case when u.roles='STUDENT' then s.email else p.email end email,
               case when u.roles='STUDENT' and p.id is null then s.registration_number
                    when u.roles='PROFESSOR' and s.id is null then p.registration_number end matricula
        from usuarios u left join student s on s.usuario_id=u.id left join professors p on p.usuario_id=u.id
        where u.roles in ('STUDENT','PROFESSOR')
        """;

    private static String mascarar(String email) {
        if (email == null || !email.matches("[^@\\s]+@[^@\\s]+")) return null;
        return email.charAt(0) + "***@" + email.substring(email.indexOf('@') + 1);
    }

    private List<Conta> consultar(String filtro, Object... parametros) {
        return db.query("select * from (" + BASE + ") contas " + filtro, (rs,n) -> {
            String matricula = rs.getString("matricula");
            boolean ok = matricula != null && matricula.equals(rs.getString("login"));
            return new Conta(rs.getLong("id"), rs.getString("roles"),
                    matricula == null ? null : "•••" + matricula.substring(Math.max(0,matricula.length()-4)),
                    mascarar(rs.getString("email")), Situacao.valueOf(rs.getString("situacao")),
                    ok, rs.getBoolean("convite_pendente"), rs.getLong("revisao_acesso"));
        }, parametros);
    }

    @GetMapping
    public List<Conta> buscar(@RequestParam(defaultValue="") String busca,
                              @RequestParam(required=false) RoleEnum perfil,
                              @RequestParam(required=false) Situacao situacao,
                              @RequestParam(defaultValue="0") int pagina) {
        if (pagina < 0 || pagina > 1000000 || busca.length()>254)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String termo=busca.strip();
        return consultar("""
            where (?='' or cast(id as char)=? or cast(matricula as char)=? or email=?)
              and (? is null or roles=?) and (? is null or situacao=?)
            order by id desc limit 21 offset ?
            """,termo,termo,termo,termo,perfil==null?null:perfil.name(),perfil==null?null:perfil.name(),
                situacao==null?null:situacao.name(),situacao==null?null:situacao.name(),pagina*20);
    }

    @GetMapping("/{id}")
    public Ficha ficha(@PathVariable long id) {
        var conta=consultar("where id=?",id).stream().findFirst()
                .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var historico=db.query("""
            select * from suporte_historico where alvo=? order by id desc limit 50
            """,(rs,n)->new Evento(rs.getLong("autor"),rs.getString("acao"),rs.getString("motivo"),
                rs.getString("anterior"),rs.getString("posterior"),rs.getTimestamp("criado_em").toInstant(),
                rs.getString("correlacao")),id);
        String restricao=conta.situacao()==Situacao.BLOQUEADA ? db.queryForObject(
                "select motivo from suporte_historico where alvo=? and acao='BLOQUEAR' order by id desc limit 1",
                String.class,id) : null;
        return new Ficha(conta,restricao,historico);
    }

    @PostMapping("/{id}")
    @Transactional
    public Ficha aplicar(@PathVariable long id, @AuthenticationPrincipal User autor, @RequestBody @Valid Pedido pedido) {
        var alvo=em.find(User.class,id,LockModeType.PESSIMISTIC_WRITE);
        if (alvo==null || alvo.getRoles()==RoleEnum.ADMIN || autor.getId().equals(id))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var conta=ficha(id).conta();
        if (!conta.vinculo() || pedido.revisao()!=conta.revisao())
            throw conflito("Confira o vínculo e atualize a ficha antes de continuar.");
        String motivo=pedido.motivo().strip();
        if (motivo.length()<5) throw conflito("Descreva o motivo em pelo menos 5 caracteres.");
        String antes=estado(alvo);
        String efeito="";
        switch (pedido.acao()) {
            case BLOQUEAR, DESBLOQUEAR -> {
                boolean bloquear=pedido.acao()==Acao.BLOQUEAR;
                if (alvo.isBloqueado()==bloquear) throw conflito("A conta já está nessa situação.");
                alvo.setBloqueado(bloquear);
                alvo.revogar();
            }
            case REVOGAR -> alvo.revogar();
            case CONVIDAR, RECUPERAR -> {
                if (conta.email()==null) throw conflito("Confira o e-mail cadastrado.");
                String tabela=alvo.getRoles()==RoleEnum.STUDENT ? "student" : "professors";
                String email=db.queryForObject("select email from "+tabela+" where usuario_id=? for update",String.class,id);
                if (!conta.email().equals(mascarar(email))) throw conflito("Atualize a ficha e confirme o e-mail.");
                sessoes.enviarLink(alvo,email,pedido.acao()==Acao.CONVIDAR);
                efeito=pedido.acao()==Acao.CONVIDAR ? " · convite enviado" : " · recuperação enviada";
            }
        }
        em.flush();
        db.update("""
            insert into suporte_historico(alvo,autor,acao,motivo,anterior,posterior,correlacao)
            values(?,?,?,?,?,?,?)
            """,id,autor.getId(),pedido.acao().name(),motivo,antes,estado(alvo)+efeito,MDC.get("requestId"));
        return ficha(id);
    }

    private String estado(User user) {
        return (user.isBloqueado() ? "Bloqueada" : user.isConvitePendente() ? "Convite pendente" : "Ativa")
                + " · acesso " + user.getRevisaoAcesso();
    }

    private ResponseStatusException conflito(String motivo) {
        return new ResponseStatusException(HttpStatus.CONFLICT,motivo);
    }
}
