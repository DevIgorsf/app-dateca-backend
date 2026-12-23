package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.InscricaoPush;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Aparelhos inscritos no Web Push. Um endereço pertence a um só aluno: inscrevê-lo de novo o transfere. */
public interface RegistroInscricoes {
    void inscrever(UUID aluno, InscricaoPush inscricao, Instant agora);

    /** Apaga as mais antigas do aluno além das {@code manter} mais recentes. */
    void limitar(UUID aluno, int manter);

    /** Só cancela o endereço do próprio aluno. */
    void cancelar(UUID aluno, String endpoint);

    /** O serviço de push avisou que o endereço não vale mais. */
    void remover(String endpoint);

    List<InscricaoPush> doAluno(UUID aluno);
}
