package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.avisos.contracts.DestinatarioDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class DestinatarioDaContaAlunos implements DestinatarioDaConta {
    private final AlunosDaConta alunos;

    @Override
    public Optional<UUID> destinatario(ContaAutenticada conta) {
        return alunos.alunoDaConta(conta);
    }
}
