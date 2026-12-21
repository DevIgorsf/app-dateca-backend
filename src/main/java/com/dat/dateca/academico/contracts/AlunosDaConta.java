package com.dat.dateca.academico.contracts;

import com.dat.dateca.identidade.contracts.ContaAutenticada;

import java.util.Optional;
import java.util.UUID;

public interface AlunosDaConta {
    /** Perfil de aluno vinculado à conta por usuario_id. Vazio para conta sem papel STUDENT ou sem vínculo. */
    Optional<UUID> alunoDaConta(ContaAutenticada conta);

    /** Como {@link #alunoDaConta}, para casos de uso que tratam a ausência de perfil como nulo. */
    default UUID idDoAluno(ContaAutenticada conta) {
        return alunoDaConta(conta).orElse(null);
    }
}
