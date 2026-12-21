package com.dat.dateca.domain.friendship;

import com.dat.dateca.academico.contracts.PerfilAluno;

import java.time.LocalDateTime;
import java.util.UUID;

public record FriendDTO(
        UUID id,
        Long registrationNumber,
        String name,
        int points,
        LocalDateTime friendSince
) {
    public FriendDTO(PerfilAluno student, LocalDateTime friendSince) {
        this(
                student.id(),
                student.matricula(),
                student.nome(),
                student.pontos(),
                friendSince
        );
    }
}
