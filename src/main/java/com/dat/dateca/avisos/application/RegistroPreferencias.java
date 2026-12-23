package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/** Categorias silenciadas por cada destinatário. */
public interface RegistroPreferencias {
    Set<Categoria> silenciadas(Destinatario destinatario);

    /** Quem, entre os destinatários, silenciou a categoria. */
    Set<Destinatario> silenciaram(Collection<? extends Destinatario> destinatarios, Categoria categoria);

    /** Troca as escolhas do destinatário pelas informadas. */
    void salvar(Destinatario destinatario, Set<Categoria> silenciadas, Instant agora);
}
