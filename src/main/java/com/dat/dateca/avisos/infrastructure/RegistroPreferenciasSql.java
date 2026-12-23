package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.application.RegistroPreferencias;
import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Uma linha por categoria silenciada; sem linha, o destinatário recebe. */
@Component
@RequiredArgsConstructor
class RegistroPreferenciasSql implements RegistroPreferencias {
    private static final int BLOCO = 500;

    private final JdbcTemplate db;

    @Override
    public Set<Categoria> silenciadas(Destinatario destinatario) {
        var lidas = switch (destinatario) {
            case Destinatario.Aluno a -> db.queryForList(
                    "select categoria from aviso_silenciado where aluno_id = uuid_to_bin(?)", String.class, a.id().toString());
            case Destinatario.Conta c -> db.queryForList(
                    "select categoria from aviso_silenciado where conta_id = ?", String.class, c.id());
        };
        var categorias = EnumSet.noneOf(Categoria.class);
        for (String nome : lidas) categorias.add(Categoria.valueOf(nome));
        return categorias;
    }

    @Override
    public Set<Destinatario> silenciaram(Collection<? extends Destinatario> destinatarios, Categoria categoria) {
        var alunos = new ArrayList<String>();
        var contas = new ArrayList<Long>();
        for (Destinatario d : destinatarios) {
            switch (d) {
                case Destinatario.Aluno a -> alunos.add(a.id().toString());
                case Destinatario.Conta c -> contas.add(c.id());
            }
        }
        var fora = new HashSet<Destinatario>();
        for (List<String> bloco : blocos(alunos))
            db.queryForList("select bin_to_uuid(aluno_id) from aviso_silenciado where categoria = ? and aluno_id in ("
                    + marcadores(bloco.size(), "uuid_to_bin(?)") + ")", String.class, parametros(categoria, bloco))
                    .forEach(id -> fora.add(new Destinatario.Aluno(UUID.fromString(id))));
        for (List<Long> bloco : blocos(contas))
            db.queryForList("select conta_id from aviso_silenciado where categoria = ? and conta_id in ("
                    + marcadores(bloco.size(), "?") + ")", Long.class, parametros(categoria, bloco))
                    .forEach(id -> fora.add(new Destinatario.Conta(id)));
        return fora;
    }

    @Override
    public void salvar(Destinatario destinatario, Set<Categoria> silenciadas, Instant agora) {
        switch (destinatario) {
            case Destinatario.Aluno a -> {
                db.update("delete from aviso_silenciado where aluno_id = uuid_to_bin(?)", a.id().toString());
                for (Categoria c : silenciadas)
                    db.update("insert into aviso_silenciado (aluno_id, categoria, silenciado_em) values (uuid_to_bin(?), ?, ?)",
                            a.id().toString(), c.name(), Timestamp.from(agora));
            }
            case Destinatario.Conta c -> {
                db.update("delete from aviso_silenciado where conta_id = ?", c.id());
                for (Categoria categoria : silenciadas)
                    db.update("insert into aviso_silenciado (conta_id, categoria, silenciado_em) values (?, ?, ?)",
                            c.id(), categoria.name(), Timestamp.from(agora));
            }
        }
    }

    private static <T> List<List<T>> blocos(List<T> itens) {
        var blocos = new ArrayList<List<T>>();
        for (int i = 0; i < itens.size(); i += BLOCO) blocos.add(itens.subList(i, Math.min(itens.size(), i + BLOCO)));
        return blocos;
    }

    private static String marcadores(int quantos, String marcador) {
        return String.join(",", java.util.Collections.nCopies(quantos, marcador));
    }

    private static Object[] parametros(Categoria categoria, List<?> valores) {
        var todos = new ArrayList<Object>(valores.size() + 1);
        todos.add(categoria.name());
        todos.addAll(valores);
        return todos.toArray();
    }
}
