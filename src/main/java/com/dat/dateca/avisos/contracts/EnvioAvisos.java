package com.dat.dateca.avisos.contracts;

import java.util.Collection;
import java.util.UUID;

public interface EnvioAvisos {
    void enviar(Collection<UUID> alunos, Aviso aviso);
}
