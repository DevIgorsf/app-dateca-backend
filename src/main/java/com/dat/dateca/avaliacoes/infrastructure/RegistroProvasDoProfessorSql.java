package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroProvasDoProfessor;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroProvasDoProfessorSql implements RegistroProvasDoProfessor {
    private final JdbcTemplate db;
    private final ProvaRepository provas;

    @Override
    public List<Prova> doAutor(long conta) {
        return provas.findByUsuarioImportadorIdOrderByCriadaEmDesc(conta);
    }

    @Override
    public Optional<Prova> prova(UUID id) {
        return provas.findById(id);
    }

    @Override
    public Map<UUID, Numeros> numeros(long conta) {
        var numeros = new HashMap<UUID, Numeros>();
        db.query("""
                select bin_to_uuid(p.id) id,
                       (select count(*) from prova_questao q where q.prova_id = p.id) questoes,
                       (select count(*) from prova_submissao s where s.prova_id = p.id) entregas,
                       (select count(*) from prova_tentativa t where t.prova_id = p.id and t.finalizada_em is null) andamento,
                       (select count(*) from questao_revisao r join prova_questao q on r.questao = bin_to_uuid(q.id)
                         where q.prova_id = p.id and r.estado in ('ABERTA', 'EM_ANALISE')) relatos,
                       a.turma_id turma
                from prova p left join turma_aplicacao a on a.prova_id = p.id
                where p.usuario_importador_id = ?
                """, r -> {
            String turma = r.getString("turma");
            numeros.put(UUID.fromString(r.getString("id")), new Numeros(r.getInt("questoes"), r.getLong("entregas"),
                    r.getLong("andamento"), r.getLong("relatos"), turma == null ? null : UUID.fromString(turma)));
        }, conta);
        return numeros;
    }
}
