package com.dat.dateca.domain.friendship;

import com.dat.dateca.academico.contracts.PerfilAluno;

import java.time.LocalDateTime;
import java.util.UUID;

/** @param apareceNoRanking false quando o amigo saiu dos rankings: o aplicativo não o mostra no ranking dos amigos */
public record FriendDTO(
        UUID id,
        Long registrationNumber,
        String name,
        int points,
        LocalDateTime friendSince,
        boolean apareceNoRanking
) {
    public FriendDTO(PerfilAluno student, LocalDateTime friendSince) {
        this(
                student.id(),
                student.matricula(),
                student.nome(),
                student.pontos(),
                friendSince,
                !student.rankingOculto()
        );
    }
}
