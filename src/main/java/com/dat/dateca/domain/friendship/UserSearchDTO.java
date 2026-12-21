package com.dat.dateca.domain.friendship;

import com.dat.dateca.academico.contracts.PerfilAluno;

import java.util.UUID;

public record UserSearchDTO(
        UUID id,
        Long registrationNumber,
        String name,
        long friendsCount,
        RelationshipStatus relationshipStatus
) {
    public UserSearchDTO(PerfilAluno student, long friendsCount, RelationshipStatus relationshipStatus) {
        this(
                student.id(),
                student.matricula(),
                student.nome(),
                friendsCount,
                relationshipStatus
        );
    }
}
