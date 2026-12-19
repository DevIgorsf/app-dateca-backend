package com.dat.dateca.domain.question;

import com.dat.dateca.domain.caderno.CadernoService;
import com.dat.dateca.domain.desempenho.*;
import com.dat.dateca.domain.notificacao.*;
import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class RevisaoAplicacaoService {
    private final JdbcTemplate db;
    private final ProvaRepository provas;
    private final ProvaSubmissaoRepository entregas;
    private final DesempenhoQuestaoRepository desempenho;
    private final CadernoService caderno;
    private final StudentRepository alunos;
    private final Notificacoes avisos;
    private final Clock clock;

    public enum Tipo { TEXTO, FUTURA, GABARITO, ANULAR, DESCARTAR }
    public record Proposta(@NotNull Tipo tipo, Character alternativa, @Size(max=10000) String enunciado,
                           @NotBlank @Size(max=1200) String parecer, @NotBlank @Size(max=1200) String comunicado) {
        boolean recalcula() { return tipo == Tipo.GABARITO || tipo == Tipo.ANULAR; }
    }
    public record Previa(int rodada, long ultimaRevisao, UUID prova, int versao, String turma,
                         Character anterior, int entregas, int aumentos, int reducoes, int pontosPorQuestao,
                         @NotNull @Valid Proposta proposta) {}
    private record Contexto(Prova prova, ProvaQuestao questao, int rodada, String estado, String turma) {}
    private record Mudanca(ProvaSubmissao entrega, int delta) {}
    private record Calculo(Previa previa, List<Mudanca> mudancas) {}

    private Contexto contexto(User user, long id) {
        var chave = db.queryForList("""
                select bin_to_uuid(q.prova_id) from questao_revisao r
                join prova_questao q on bin_to_uuid(q.id)=r.questao where r.id=?
                """,String.class,id).stream().findFirst().orElseThrow(ProvaAccessDeniedException::new);
        var prova = provas.findLockedById(UUID.fromString(chave)).orElseThrow(ProvaAccessDeniedException::new);
        if (user.getRoles()!=RoleEnum.ADMIN && (user.getRoles()!=RoleEnum.PROFESSOR ||
                !user.getId().equals(prova.getUsuarioImportadorId()))) throw new ProvaAccessDeniedException();
        return db.query("""
                select r.questao,r.rodada,r.estado,t.nome from questao_revisao r
                left join turma_aplicacao a on a.prova_id=uuid_to_bin(?)
                left join turma t on t.id=a.turma_id where r.id=? for update
                """,(rs,n)-> {
            UUID qid=UUID.fromString(rs.getString(1));
            var q=prova.getQuestoes().stream().filter(item->item.getId().equals(qid)).findFirst().orElseThrow();
            return new Contexto(prova,q,rs.getInt(2),rs.getString(3),rs.getString(4));
        },chave,id).getFirst();
    }

    public Previa simular(User user, long id, Proposta proposta) {
        return calcular(contexto(user,id),proposta).previa();
    }

    private Calculo calcular(Contexto c, Proposta p) {
        if (!Set.of("ABERTA","EM_ANALISE").contains(c.estado()))
            throw new ProvaConflitoException("Este relato já foi concluído.");
        var q=c.questao();
        if (p.tipo()==Tipo.FUTURA || p.tipo()==Tipo.GABARITO) {
            if (p.alternativa()==null || "ABCDE".indexOf(p.alternativa())<0 || !q.possuiAlternativa(p.alternativa()))
                throw new ProvaInvalidaException("Escolha uma alternativa existente.");
        } else if (p.alternativa()!=null) throw new ProvaInvalidaException("Alternativa inesperada.");
        if (p.tipo()==Tipo.TEXTO && (p.enunciado()==null || p.enunciado().isBlank()))
            throw new ProvaInvalidaException("Informe o enunciado corrigido.");
        var ultima=db.queryForObject("select coalesce(max(id),0) from revisao_publicada where prova_id=uuid_to_bin(?)",
                Long.class,c.prova().getId().toString());
        var lista=entregas.findWithRespostasByProva_Id(c.prova().getId());
        List<Mudanca> mudancas=new ArrayList<>();
        int mais=0, menos=0;
        if (p.recalcula()) for (var s:lista) {
            Character resposta=null;
            for (var r:s.getRespostas()) if (q.getId().equals(r.getProvaQuestaoId())) resposta=r.getRespostaEscolhida();
            boolean acertou=p.tipo()==Tipo.ANULAR || p.alternativa().equals(resposta);
            int delta=Boolean.compare(acertou,q.acertou(resposta));
            if (delta>0) mais++;
            if (delta<0) menos++;
            mudancas.add(new Mudanca(s,delta));
        }
        return new Calculo(new Previa(c.rodada(),ultima,c.prova().getId(),c.prova().getVersao(),c.turma(),
                q.getCorrectAnswer(),lista.size(),mais,menos,c.prova().getDificuldade().getKey(),p),mudancas);
    }

    public void publicar(User user, long id, Previa confirmada) {
        var c=contexto(user,id);
        if (!db.queryForList("select id from revisao_publicada where relato_id=? and rodada=?",
                Long.class,id,confirmada.rodada()).isEmpty()) return;
        var calculo=calcular(c,confirmada.proposta());
        if (!calculo.previa().equals(confirmada))
            throw new ProvaConflitoException("Os dados da aplicação mudaram. Simule novamente.");
        var p=confirmada.proposta();
        var q=c.questao();
        db.update("""
                insert into revisao_publicada(relato_id,rodada,questao,prova_id,titulo,versao,turma,autor_id,
                aprovador_id,descricao,parecer,comunicado,tipo,anterior,alternativa,enunciado,entregas,aumentos,reducoes)
                select id,rodada,questao,uuid_to_bin(?),?,?,?,usuario_id,?,descricao,?,?,?,?,?,?,?,?,?
                from questao_revisao where id=?
                """,c.prova().getId().toString(),c.prova().getTitulo(),confirmada.versao(),c.turma(),user.getId(),
                p.parecer(),p.comunicado(),p.tipo().name(),letra(q.getCorrectAnswer()),letra(p.alternativa()),
                p.tipo()==Tipo.TEXTO?p.enunciado():null,confirmada.entregas(),confirmada.aumentos(),confirmada.reducoes(),id);
        long revisao=db.queryForObject("select id from revisao_publicada where relato_id=? and rodada=?",
                Long.class,id,c.rodada());
        db.update("update questao_revisao set estado=?,parecer=? where id=?",
                p.tipo()==Tipo.DESCARTAR?"DESCARTADA":"RESOLVIDA",p.parecer(),id);
        if (p.recalcula()) q.corrigirGabarito(p.alternativa());
        var destinatarios=new HashSet<>(db.queryForList("""
                select bin_to_uuid(s.id) from student s join questao_revisao r on r.usuario_id=s.usuario_id where r.id=?
                """,String.class,id));
        for (var m:calculo.mudancas()) {
            var s=m.entrega();
            int antes=s.getPontuacao();
            if (m.delta()!=0) {
                s.ajustarAcertos(m.delta());
                var linha=desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA,s.getId()).stream()
                        .filter(l->l.getProvaQuestaoId().equals(q.getId())).findFirst()
                        .orElseThrow(()->new ProvaConflitoException("Entrega sem desempenho. Reprocesse o histórico antes de corrigir."));
                caderno.corrigirEntrega(linha,c.prova(),m.delta()>0);
            }
            db.update("""
                    insert into revisao_nota values (?,uuid_to_bin(?),uuid_to_bin(?),?,?)
                    """,revisao,s.getId().toString(),s.getStudentId().toString(),antes,s.getPontuacao());
            destinatarios.add(s.getStudentId().toString());
        }
        for (var aluno:destinatarios) avisos.enviar(UUID.fromString(aluno),new NovaNotificacao(
                TipoNotificacao.REVISAO_PUBLICADA,"Análise concluída","Consulte o histórico de correções da prova.",
                "/client/revisoes","REVISAO:"+revisao));
    }

    private static String letra(Character c) { return c==null?null:c.toString(); }

    public record DecisaoDocente(long id, long relato, String titulo, int versao, int numero, String turma,
                                  String tipo, String parecer, String comunicado, int entregas, int aumentos,
                                  int reducoes, long aprovador, LocalDateTime data) {}

    @Transactional(readOnly=true)
    public List<DecisaoDocente> historico(User user) {
        if (user.getRoles()!=RoleEnum.ADMIN && user.getRoles()!=RoleEnum.PROFESSOR)
            throw new ProvaAccessDeniedException();
        return db.query("""
                select r.*,q.ordem+1 numero from revisao_publicada r
                join prova p on p.id=r.prova_id join prova_questao q on q.id=uuid_to_bin(r.questao)
                where ? or p.usuario_importador_id=? order by r.id desc
                """,(rs,i)->new DecisaoDocente(rs.getLong("id"),rs.getLong("relato_id"),rs.getString("titulo"),
                rs.getInt("versao"),rs.getInt("numero"),rs.getString("turma"),rs.getString("tipo"),
                rs.getString("parecer"),rs.getString("comunicado"),rs.getInt("entregas"),rs.getInt("aumentos"),
                rs.getInt("reducoes"),rs.getLong("aprovador_id"),rs.getObject("publicada_em",LocalDateTime.class)),
                user.getRoles()==RoleEnum.ADMIN,user.getId());
    }

    public record Historico(long id, long relato, String titulo, int versao, int numero, String turma, String tipo,
                            String comunicado, Integer antes, Integer depois, LocalDateTime data) {}

    @Transactional(readOnly=true)
    public List<Historico> minhas(User user) {
        var aluno=alunos.findByUserLogin(user.getLogin());
        if (aluno==null || user.getRoles()!=RoleEnum.STUDENT) throw new ProvaAccessDeniedException();
        return db.query("""
                select r.*,q.ordem+1 numero,n.antes,n.depois,p.gabarito_ao_final,p.data_encerramento
                from revisao_publicada r join prova p on p.id=r.prova_id
                join prova_questao q on q.id=uuid_to_bin(r.questao)
                left join revisao_nota n on n.revisao_id=r.id and n.aluno_id=uuid_to_bin(?)
                where r.autor_id=? or n.aluno_id is not null order by r.id desc
                """,(rs,i)-> {
            var fim=rs.getObject("data_encerramento",java.time.LocalDate.class);
            boolean livre=!rs.getBoolean("gabarito_ao_final") || fim!=null && fim.isBefore(java.time.LocalDate.now(clock));
            return new Historico(rs.getLong("id"),rs.getLong("relato_id"),rs.getString("titulo"),rs.getInt("versao"),
                    rs.getInt("numero"),rs.getString("turma"),livre?rs.getString("tipo"):null,
                    livre?rs.getString("comunicado"):"Decisão disponível após a liberação do gabarito.",
                    livre?rs.getObject("antes",Integer.class):null,livre?rs.getObject("depois",Integer.class):null,
                    rs.getObject("publicada_em",LocalDateTime.class));
        },aluno.getId().toString(),user.getId());
    }
}
