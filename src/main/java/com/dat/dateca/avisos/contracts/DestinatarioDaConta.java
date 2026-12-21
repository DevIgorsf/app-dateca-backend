package com.dat.dateca.avisos.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;

import java.util.Optional;
import java.util.UUID;

/** Caixa de avisos da conta. Implementada por Acadêmico, porque hoje só alunos recebem avisos. */
public interface DestinatarioDaConta {
    Optional<UUID> destinatario(ContaAutenticada conta);
}
