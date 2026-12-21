package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class AlunosDaContaJpa implements AlunosDaConta {
    private final EntityManager em;

    @Override
    public Optional<UUID> alunoDaConta(ContaAutenticada conta) {
        if (conta == null || conta.papel() != Papel.STUDENT) return Optional.empty();
        return em.createQuery("select s.id from Student s where s.usuarioId = :conta", UUID.class)
                .setParameter("conta", conta.contaId()).getResultStream().findFirst();
    }
}
