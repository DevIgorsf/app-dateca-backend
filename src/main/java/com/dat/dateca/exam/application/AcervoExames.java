package com.dat.dateca.exam.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.exam.domain.Exam;

import java.util.Optional;
import java.util.UUID;

/** Persistência usada na publicação e no versionamento de exames. */
public interface AcervoExames {
    Exam gravar(Exam exame);

    Optional<Exam> exame(UUID id);

    Optional<Exam> travarExame(UUID id);

    Prova gravar(Prova prova);

    Optional<Prova> prova(UUID id);

    Optional<Prova> travarProva(UUID id);

    Optional<UUID> atividadeDoExame(UUID exameId);
}
