package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroAplicacoes;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroAplicacoesSql implements RegistroAplicacoes {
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

    private final JdbcTemplate db;
    private final ProvaRepository provas;

    @Override
    public void aplicar(UUID prova, UUID turma) {
        provas.flush();
        db.update("insert into turma_aplicacao(prova_id,turma_id) values(uuid_to_bin(?),?)", prova.toString(),
                turma.toString());
    }

    @Override
    public boolean aplicada(UUID prova, UUID turma) {
        return !db.queryForList("select turma_id from turma_aplicacao where turma_id=? and prova_id=uuid_to_bin(?)",
                String.class, turma.toString(), prova.toString()).isEmpty();
    }

    @Override
    public List<UUID> daTurma(UUID turma) {
        return db.query("select bin_to_uuid(prova_id) from turma_aplicacao where turma_id=? order by publicada_em desc",
                (r, i) -> UUID.fromString(r.getString(1)), turma.toString());
    }

    @Override
    public Optional<Prova> prova(UUID id) {
        return provas.findById(id);
    }

    @Override
    public Optional<Prova> travarProva(UUID id) {
        return provas.findLockedById(id);
    }

    @Override
    public void convocar(UUID prova, UUID aluno, long autor) {
        db.update("""
                insert into turma_convocacao(prova_id,aluno_id,incluido_por)
                values(uuid_to_bin(?),uuid_to_bin(?),?)
                """, prova.toString(), aluno.toString(), autor);
    }

    @Override
    public boolean convocado(UUID prova, UUID aluno) {
        return !db.queryForList("select 1 from turma_convocacao where prova_id=uuid_to_bin(?) and aluno_id=uuid_to_bin(?)",
                Integer.class, prova.toString(), aluno.toString()).isEmpty();
    }

    @Override
    public boolean dispensar(UUID prova, UUID aluno, long autor) {
        return db.update("""
                update turma_convocacao c set dispensado_por=?, dispensado_em=current_timestamp(6)
                where c.prova_id=uuid_to_bin(?) and c.aluno_id=uuid_to_bin(?) and c.dispensado_em is null
                and not exists (select 1 from prova_tentativa t where t.student_id=c.aluno_id and t.prova_id=c.prova_id)
                and not exists (select 1 from prova_submissao s where s.student_id=c.aluno_id and s.prova_id=c.prova_id)
                """, autor, prova.toString(), aluno.toString()) == 1;
    }

    @Override
    public List<Convocado> convocados(UUID prova, LocalDate hoje) {
        return db.query("select bin_to_uuid(c.aluno_id),c.incluido_em,c.incluido_por," + SITUACAO + FONTES
                        + " where c.prova_id=uuid_to_bin(?)",
                (r, i) -> new Convocado(UUID.fromString(r.getString(1)), r.getObject(2, LocalDateTime.class),
                        r.getLong(3), r.getString(4)), hoje, prova.toString());
    }

    @Override
    public Set<UUID> provas(UUID aluno) {
        if (aluno == null) return Set.of();
        return new HashSet<>(db.query("""
                select bin_to_uuid(prova_id) from turma_convocacao
                where aluno_id=uuid_to_bin(?) and dispensado_em is null
                """, (r, i) -> UUID.fromString(r.getString(1)), aluno.toString()));
    }

    @Override
    public List<UUID> destinatarios(UUID prova) {
        return db.query("""
                select bin_to_uuid(aluno_id) from turma_convocacao
                where prova_id=uuid_to_bin(?) and dispensado_em is null
                """, (r, i) -> UUID.fromString(r.getString(1)), prova.toString());
    }

    @Override
    public List<Long> docentes(UUID prova) {
        return db.queryForList("""
                select distinct t.docente_id from turma_aplicacao a join turma t on t.id=a.turma_id
                where a.prova_id=uuid_to_bin(?) order by t.docente_id
                """, Long.class, prova.toString());
    }

    @Override
    public java.util.Map<UUID, Integer> acertos(UUID prova) {
        java.util.Map<UUID, Integer> acertos = new java.util.HashMap<>();
        db.query("select bin_to_uuid(student_id), acertos from prova_submissao where prova_id=uuid_to_bin(?)",
                r -> { acertos.put(UUID.fromString(r.getString(1)), r.getInt(2)); }, prova.toString());
        return acertos;
    }

    @Override
    public List<Marcacao> marcacoes(UUID prova) {
        return db.query("""
                select bin_to_uuid(s.student_id), bin_to_uuid(r.prova_questao_id), r.resposta_escolhida
                from prova_submissao s join prova_submissao_respostas r on r.submissao_id = s.id
                where s.prova_id = uuid_to_bin(?) and r.resposta_escolhida is not null
                """, (r, i) -> new Marcacao(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)),
                Character.toUpperCase(r.getString(3).charAt(0))), prova.toString());
    }

    @Override
    public List<ProvaDoAluno> doAluno(UUID aluno, LocalDate hoje) {
        return db.query("""
                select bin_to_uuid(p.id),x.turma_id,p.titulo,p.data_abertura,p.data_encerramento,p.duracao_minutos,
                p.gabarito_ao_final,
                """ + SITUACAO + FONTES + """
                join turma_aplicacao x on x.prova_id=c.prova_id
                where c.aluno_id=uuid_to_bin(?) order by x.publicada_em desc
                """, (r, i) -> new ProvaDoAluno(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)),
                r.getString(3), r.getObject(4, LocalDate.class), r.getObject(5, LocalDate.class),
                r.getObject(6, Integer.class), r.getBoolean(7), r.getString(8)), hoje, aluno.toString());
    }

    @Override
    public List<Lembrete> pendentesNoUltimoDia(LocalDate hoje) {
        return db.query("""
                select bin_to_uuid(c.aluno_id), bin_to_uuid(p.id), p.titulo
                from turma_convocacao c join prova p on p.id=c.prova_id
                where c.dispensado_em is null and p.data_encerramento=? and p.publicada=true
                  and not exists (select 1 from prova_submissao s where s.prova_id=p.id and s.student_id=c.aluno_id)
                """, (r, i) -> new Lembrete(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)),
                r.getString(3)), hoje);
    }
}
