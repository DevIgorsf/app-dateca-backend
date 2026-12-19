package com.dat.dateca.domain.turma;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
@Transactional
@RequiredArgsConstructor
public class TurmaService {
    private final JdbcTemplate db;
    private final StudentRepository alunos;
    private final ProvaRepository provas;
    private final MontagemProvaService montagem;
    private final Convocacoes convocacoes;
    private final Clock clock;

    public record Cadastro(@NotBlank @Size(max=120) String nome, @NotBlank @Size(max=120) String disciplina,
                           @NotBlank @Size(max=60) String periodo) {}
    public record Turma(UUID id, String nome, String disciplina, String periodo, boolean ativa,
                        String convite, LocalDate validade) {}
    public record Aluno(UUID id, String nome) {}
    public record Movimento(String nome, boolean entrada, LocalDateTime data) {}
    public record Participante(UUID id, String nome, String situacao, LocalDateTime inclusao, long responsavel) {}
    public record Aplicacao(UUID id, String titulo, int versao, LocalDate abertura, LocalDate encerramento,
                            Integer minutos, boolean gabaritoAoFinal, String status, List<Participante> participantes,
                            int elegiveis, int entregas, int ausentes, Double adesao) {}
    public record Detalhe(Turma turma, List<Aluno> alunos, List<Movimento> historico, List<Aplicacao> aplicacoes) {}
    public record Publicacao(@NotNull @Valid MontagemProvaService.Pedido prova,
                             @NotEmpty List<@NotNull UUID> destinatarios) {}
    public record Recebida(UUID provaId, String turma, String titulo, String situacao, String status,
                           LocalDate abertura, LocalDate encerramento, Integer minutos, boolean gabaritoAoFinal) {}
    public record Painel(List<Turma> turmas, List<Recebida> provas) {}

    private UUID aluno(User usuario) {
        if (usuario.getRoles() != RoleEnum.STUDENT) throw new ProvaAccessDeniedException();
        var perfil = alunos.findByUserLogin(usuario.getLogin());
        if (perfil == null) throw new ProvaAccessDeniedException("Perfil de aluno não vinculado.");
        return perfil.getId();
    }

    private void docente(User usuario) {
        if (usuario.getRoles() != RoleEnum.PROFESSOR && usuario.getRoles() != RoleEnum.ADMIN)
            throw new ProvaAccessDeniedException("Acesso restrito ao painel docente.");
    }

    private static final String BASE = "select t.* from turma t ";
    private static final org.springframework.jdbc.core.RowMapper<Turma> MAPA = (r,i) -> new Turma(
            UUID.fromString(r.getString("id")), r.getString("nome"), r.getString("disciplina"),
            r.getString("periodo"), r.getBoolean("ativa"), r.getString("convite"), r.getObject("validade",LocalDate.class));

    private Turma propria(User usuario, UUID id) {
        docente(usuario);
        return db.query(BASE + "where t.id=? and t.docente_id=? for update", MAPA, id.toString(), usuario.getId())
                .stream().findFirst().orElseThrow(() -> new ProvaAccessDeniedException("Turma indisponível."));
    }

    private Turma ativa(User usuario, UUID id) {
        var turma = propria(usuario,id);
        if (!turma.ativa()) throw new ProvaConflitoException("Turma arquivada.");
        return turma;
    }

    public List<Turma> listar(User usuario) {
        docente(usuario);
        return db.query(BASE + "where t.docente_id=? order by ativa desc, criada_em desc", MAPA, usuario.getId());
    }

    public Turma criar(User usuario, Cadastro dados) {
        docente(usuario);
        var id = UUID.randomUUID();
        db.update("insert into turma(id,docente_id,nome,disciplina,periodo) values (?,?,?,?,?)",
                id.toString(),usuario.getId(),dados.nome().strip(),dados.disciplina().strip(),dados.periodo().strip());
        return propria(usuario,id);
    }

    public void arquivar(User usuario, UUID id, boolean arquivada) {
        propria(usuario,id);
        db.update("update turma set ativa=?, convite=null, validade=null where id=?", !arquivada,id.toString());
    }

    public void convite(User usuario, UUID id, LocalDate fim) {
        ativa(usuario,id);
        if (fim != null && fim.isBefore(LocalDate.now(clock))) throw new ProvaInvalidaException("Validade já encerrada.");
        db.update("update turma set convite=?,validade=? where id=?",
                fim == null ? null : UUID.randomUUID().toString(),fim,id.toString());
    }

    public void entrar(User usuario, UUID codigo) {
        var aluno = aluno(usuario);
        var turma = db.query(BASE + "where t.ativa and t.convite=? and t.validade>=? for update",MAPA,
                codigo.toString(),LocalDate.now(clock)).stream().findFirst()
                .orElseThrow(() -> new ProvaInvalidaException("Convite inválido, revogado ou expirado."));
        matricular(usuario,turma.id(),aluno,true);
    }

    public void remover(User usuario, UUID turma, UUID estudante) {
        ativa(usuario,turma);
        matricular(usuario,turma,estudante,false);
    }

    public void sair(User usuario, UUID turma) {
        var estudante = aluno(usuario);
        db.queryForList("select id from turma where id=? for update",String.class,turma.toString());
        matricular(usuario,turma,estudante,false);
    }

    private void matricular(User usuario, UUID turma, UUID aluno, boolean entrada) {
        var atual = db.queryForList("select ativa from turma_matricula where turma_id=? and aluno_id=uuid_to_bin(?) for update",
                Boolean.class,turma.toString(),aluno.toString());
        if (atual.isEmpty() && !entrada) throw new ProvaInvalidaException("Matrícula inexistente.");
        if (!atual.isEmpty() && atual.getFirst() == entrada) return;
        db.update("""
                insert into turma_matricula(turma_id,aluno_id,ativa) values (?,uuid_to_bin(?),?)
                on duplicate key update ativa=?
                """,turma.toString(),aluno.toString(),entrada,entrada);
        db.update("insert into turma_movimento(turma_id,aluno_id,autor_id,entrada) values (?,uuid_to_bin(?),?,?)",
                turma.toString(),aluno.toString(),usuario.getId(),entrada);
    }

    private List<Aluno> matriculados(UUID id) {
        return db.query("""
                select bin_to_uuid(s.id),s.name from turma_matricula m join student s on s.id=m.aluno_id
                where m.turma_id=? and m.ativa order by s.name,s.id
                """,(r,i) -> new Aluno(UUID.fromString(r.getString(1)),r.getString(2)),id.toString());
    }

    public Detalhe detalhe(User usuario, UUID id) {
        var turma = propria(usuario,id);
        var lista = matriculados(id);
        var historico = db.query("""
                select s.name,m.entrada,m.registrado_em from turma_movimento m join student s on s.id=m.aluno_id
                where m.turma_id=? order by m.id desc
                """,(r,i) -> new Movimento(r.getString(1),r.getBoolean(2),r.getObject(3,LocalDateTime.class)),id.toString());
        var ids = db.queryForList("select bin_to_uuid(prova_id) from turma_aplicacao where turma_id=? order by publicada_em desc",
                String.class,id.toString());
        return new Detalhe(turma,lista,historico,ids.stream().map(s -> relatorio(UUID.fromString(s))).toList());
    }

    public MontagemProvaService.Publicada publicar(User usuario, UUID id, Publicacao pedido) {
        ativa(usuario,id);
        var atuais = matriculados(id).stream().map(Aluno::id).toList();
        if (atuais.isEmpty() || atuais.size()!=pedido.destinatarios().size() ||
                !new HashSet<>(atuais).equals(new HashSet<>(pedido.destinatarios())))
            throw new ProvaConflitoException("A lista da turma mudou. Atualize a prévia antes de publicar.");
        var prova = montagem.montarParaTurma(pedido.prova(),usuario);
        provas.flush();
        db.update("insert into turma_aplicacao(prova_id,turma_id) values(uuid_to_bin(?),?)",prova.getId().toString(),id.toString());
        for (var aluno : atuais) convocacoes.incluir(prova,aluno,usuario.getId());
        return new MontagemProvaService.Publicada(prova.getId(),prova.getTitulo(),prova.getQuestoes().size());
    }

    public void ajustar(User usuario, UUID turma, UUID id, UUID aluno, boolean dispensar) {
        ativa(usuario,turma);
        if (db.queryForList("select turma_id from turma_aplicacao where turma_id=? and prova_id=uuid_to_bin(?)",
                String.class,turma.toString(),id.toString()).isEmpty()) throw new ProvaAccessDeniedException();
        var prova = provas.findLockedById(id).orElseThrow(ProvaAccessDeniedException::new);
        if ("Encerrado".equals(prova.getStatusCalculado(clock))) throw new ProvaConflitoException("Avaliação encerrada.");
        if (dispensar) {
            int alteradas = db.update("""
                    update turma_convocacao c set dispensado_por=?, dispensado_em=current_timestamp(6)
                    where c.prova_id=uuid_to_bin(?) and c.aluno_id=uuid_to_bin(?) and c.dispensado_em is null
                    and not exists (select 1 from prova_tentativa t where t.student_id=c.aluno_id and t.prova_id=c.prova_id)
                    and not exists (select 1 from prova_submissao s where s.student_id=c.aluno_id and s.prova_id=c.prova_id)
                    """,usuario.getId(),id.toString(),aluno.toString());
            if (alteradas!=1) throw new ProvaConflitoException("Só é possível dispensar antes do início da tentativa.");
        } else {
            if (matriculados(turma).stream().noneMatch(a -> a.id().equals(aluno))) throw new ProvaInvalidaException("Aluno fora da turma.");
            if (!db.queryForList("select 1 from turma_convocacao where prova_id=uuid_to_bin(?) and aluno_id=uuid_to_bin(?)",
                    Integer.class,id.toString(),aluno.toString()).isEmpty()) throw new ProvaConflitoException("Aluno já convocado.");
            convocacoes.incluir(prova,aluno,usuario.getId());
        }
    }

    private static final String SITUACAO = """
            case when c.dispensado_em is not null then 'DISPENSADO'
                 when s.id is not null and t.envio_automatico then 'AUTOMATICO'
                 when s.id is not null then 'ENTREGUE'
                 when t.id is not null then 'INICIADO'
                 when p.data_encerramento < ? then 'AUSENTE'
                 else 'CONVOCADO' end
            """;
    private static final String FONTES = """
            from turma_convocacao c join prova p on p.id=c.prova_id
            left join prova_tentativa t on t.prova_id=c.prova_id and t.student_id=c.aluno_id
            left join prova_submissao s on s.prova_id=c.prova_id and s.student_id=c.aluno_id
            """;

    private Aplicacao relatorio(UUID id) {
        var prova = provas.findById(id).orElseThrow();
        var linhas = db.query("select bin_to_uuid(c.aluno_id),a.name,c.incluido_em,c.incluido_por," + SITUACAO + FONTES +
                " join student a on a.id=c.aluno_id where c.prova_id=uuid_to_bin(?) order by a.name,a.id",
                (r,i) -> new Participante(UUID.fromString(r.getString(1)),r.getString(2),r.getString(5),
                        r.getObject(3,LocalDateTime.class),r.getLong(4)),LocalDate.now(clock),id.toString());
        int total=0, entregas=0, ausentes=0;
        for (var linha : linhas) {
            switch (linha.situacao()) {
                case "DISPENSADO" -> { continue; }
                case "AUTOMATICO", "ENTREGUE" -> entregas++;
                case "AUSENTE" -> ausentes++;
            }
            total++;
        }
        return new Aplicacao(id,prova.getTitulo(),prova.getVersao(),prova.getDataAbertura(),prova.getDataEncerramento(),
                prova.getDuracaoMinutos(),prova.isGabaritoAoFinal(),prova.getStatusCalculado(clock),linhas,total,entregas,
                ausentes,total==0 ? null : Math.round(entregas*1000.0/total)/10.0);
    }

    @Transactional(readOnly=true)
    public Painel painel(User usuario) {
        String estudante = aluno(usuario).toString();
        var turmas = db.query("""
                select t.id,t.nome,t.disciplina,t.periodo,t.ativa from turma t
                join turma_matricula m on m.turma_id=t.id where m.aluno_id=uuid_to_bin(?) and m.ativa order by t.nome
                """,(r,i) -> new Turma(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getString(4),
                        r.getBoolean(5),null,null),estudante);
        var hoje = LocalDate.now(clock);
        var provasAluno = db.query("""
                select bin_to_uuid(p.id),g.nome,p.titulo,p.data_abertura,p.data_encerramento,p.duracao_minutos,p.gabarito_ao_final,
                """ + SITUACAO + FONTES + """
                join turma_aplicacao x on x.prova_id=c.prova_id join turma g on g.id=x.turma_id
                where c.aluno_id=uuid_to_bin(?) order by x.publicada_em desc
                """,(r,i) -> {
                    var inicio = r.getObject(4, LocalDate.class);
                    var fim = r.getObject(5, LocalDate.class);
                    String status = fim!=null && fim.isBefore(hoje) ? "Encerrado" : inicio!=null && inicio.isAfter(hoje) ? "Agendado" : "Ativo";
                    return new Recebida(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getString(8),status,
                            inicio,fim,r.getObject(6,Integer.class),r.getBoolean(7));
                },hoje,estudante);
        return new Painel(turmas,provasAluno);
    }
}
