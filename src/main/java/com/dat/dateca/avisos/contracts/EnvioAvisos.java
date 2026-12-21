package com.dat.dateca.avisos.contracts;

import java.util.Collection;
import java.util.UUID;

public interface EnvioAvisos {
    /** @return quantos alunos ainda não tinham este aviso */
    int enviar(Collection<UUID> alunos, Aviso aviso);

    /** Envia a todos os alunos cadastrados, menos {@code exceto}. */
    int enviarATodos(UUID exceto, Aviso aviso);
}
