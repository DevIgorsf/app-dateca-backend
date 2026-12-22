package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.PerfilAcademico;
import com.dat.dateca.academico.contracts.VinculoConta;
import com.dat.dateca.academico.contracts.VinculosAcademicos;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
class VinculosAcademicosJdbc implements VinculosAcademicos {
    private final JdbcTemplate db;

    private static String tabela(PerfilAcademico perfil) {
        return perfil == PerfilAcademico.ALUNO ? "student" : "professors";
    }

    @Override
    public VinculoConta daConta(long contaId, PerfilAcademico perfil) {
        String outra = tabela(perfil == PerfilAcademico.ALUNO ? PerfilAcademico.PROFESSOR : PerfilAcademico.ALUNO);
        boolean exclusivo = db.queryForObject("select count(*) from " + outra + " where usuario_id=?",
                Long.class, contaId) == 0;
        return db.query("select registration_number,email from " + tabela(perfil) + " where usuario_id=?",
                        (rs, n) -> new VinculoConta(rs.getString("registration_number"), rs.getString("email"), exclusivo),
                        contaId)
                .stream().findFirst().orElse(new VinculoConta(null, null, exclusivo));
    }

    @Override
    public Optional<String> emailParaEnvio(long contaId, PerfilAcademico perfil) {
        return db.queryForList("select email from " + tabela(perfil) + " where usuario_id=? for update",
                String.class, contaId).stream().findFirst();
    }

    @Override
    public Optional<String> nome(long contaId, PerfilAcademico perfil) {
        return db.queryForList("select name from " + tabela(perfil) + " where usuario_id=?", String.class, contaId)
                .stream().filter(java.util.Objects::nonNull).findFirst();
    }
}
