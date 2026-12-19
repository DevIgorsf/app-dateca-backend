package com.dat.dateca.domain.turma;

import com.dat.dateca.domain.notificacao.*;
import com.dat.dateca.domain.prova.Prova;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class Convocacoes {
    private final JdbcTemplate db;
    private final Notificacoes notificacoes;
    private final Clock clock;

    public Set<UUID> provas(UUID aluno) {
        if (aluno == null) return Set.of();
        return new HashSet<>(db.query("""
                select bin_to_uuid(prova_id) from turma_convocacao
                where aluno_id=uuid_to_bin(?) and dispensado_em is null
                """, (r,i) -> UUID.fromString(r.getString(1)), aluno.toString()));
    }

    public List<UUID> destinatarios(UUID prova) {
        return db.query("""
                select bin_to_uuid(aluno_id) from turma_convocacao
                where prova_id=uuid_to_bin(?) and dispensado_em is null
                """, (r,i) -> UUID.fromString(r.getString(1)), prova.toString());
    }

    void incluir(Prova prova, UUID aluno, long autor) {
        db.update("""
                insert into turma_convocacao(prova_id,aluno_id,incluido_por)
                values(uuid_to_bin(?),uuid_to_bin(?),?)
                """, prova.getId().toString(), aluno.toString(), autor);
        boolean futura = "Agendado".equals(prova.getStatusCalculado(clock));
        notificacoes.enviar(aluno, new NovaNotificacao(
                futura ? TipoNotificacao.PROVA_AGENDADA : TipoNotificacao.PROVA_PUBLICADA,
                "Nova avaliação da turma", prova.getTitulo() + (futura ? " · Abertura em " + prova.getDataAbertura() : " já está disponível."),
                "/client/turmas", (futura ? "AGENDADA:" : "ABERTA:") + prova.getId()));
    }

    @Scheduled(fixedDelayString = "${dateca.turmas.lembrete:PT30M}", initialDelayString = "PT1M")
    @Transactional
    public void lembrar() {
        var hoje = LocalDate.now(clock);
        // O encerramento é no fim do dia de Brasília. A chave por aluno e prova evita reenvios.
        db.query("""
                select bin_to_uuid(c.aluno_id), bin_to_uuid(p.id), p.titulo
                from turma_convocacao c join prova p on p.id=c.prova_id
                where c.dispensado_em is null and p.data_encerramento=? and p.publicada=true
                  and not exists (select 1 from prova_submissao s where s.prova_id=p.id and s.student_id=c.aluno_id)
                  and not exists (select 1 from notificacao n where n.destinatario_id=c.aluno_id
                                  and n.chave_dedup=concat('PRAZO:',bin_to_uuid(p.id)))
                """, (r,i) -> new Lembrete(UUID.fromString(r.getString(1)), r.getString(2), r.getString(3)), hoje)
                .forEach(l -> notificacoes.enviar(l.aluno(), new NovaNotificacao(TipoNotificacao.PROVA_PRAZO,
                        "Último dia para entregar", l.titulo() + " encerra hoje, no horário de Brasília.",
                        "/client/turmas", "PRAZO:" + l.prova())));
    }

    private record Lembrete(UUID aluno, String prova, String titulo) {}
}
