package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.DenunciasDeProvas;
import com.dat.dateca.avaliacoes.application.RegistroDenuncias;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroDenunciasSql implements RegistroDenuncias {
    private final JdbcTemplate db;
    private final ProvaRepository provas;
    private final ProvaSubmissaoRepository submissoes;

    @Override
    public boolean registrar(Denuncia d) {
        return db.update("""
                insert ignore into prova_denuncia (id, prova_id, student_id, motivo, detalhe, criada_em, situacao)
                values (uuid_to_bin(?), uuid_to_bin(?), uuid_to_bin(?), ?, ?, ?, ?)
                """, UUID.randomUUID().toString(), d.prova().toString(), d.aluno().toString(), d.motivo().name(),
                d.detalhe(), d.criadaEm(), d.situacao().name()) == 1;
    }

    @Override
    public List<Denuncia> todas() {
        return db.query("""
                select bin_to_uuid(prova_id), bin_to_uuid(student_id), motivo, detalhe, criada_em, situacao
                from prova_denuncia order by criada_em desc
                """, (r, i) -> new Denuncia(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)),
                DenunciasDeProvas.Motivo.valueOf(r.getString(3)), r.getString(4),
                r.getObject(5, LocalDateTime.class), Situacao.valueOf(r.getString(6))));
    }

    @Override
    public int resolverPendentes(UUID prova, Situacao situacao, long admin, LocalDateTime agora) {
        return db.update("""
                update prova_denuncia set situacao = ?, resolvida_por = ?, resolvida_em = ?
                where prova_id = uuid_to_bin(?) and situacao = 'PENDENTE'
                """, situacao.name(), admin, agora, prova.toString());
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
    public List<Prova> provas(Collection<UUID> ids) {
        return provas.findAllById(ids);
    }

    @Override
    public long participantes(UUID prova) {
        return submissoes.countByProva_Id(prova);
    }
}
