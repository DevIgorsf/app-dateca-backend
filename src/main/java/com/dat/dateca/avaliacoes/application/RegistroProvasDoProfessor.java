package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.Prova;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Provas de que a conta do painel é autora, pela coluna usuario_importador_id. */
public interface RegistroProvasDoProfessor {
    /** Contagens da prova e a turma em que foi aplicada, quando houver. */
    record Numeros(int questoes, long entregas, long emAndamento, long relatosAbertos, UUID turma) {
    }

    List<Prova> doAutor(long conta);

    Map<UUID, Numeros> numeros(long conta);

    Optional<Prova> prova(UUID id);
}
