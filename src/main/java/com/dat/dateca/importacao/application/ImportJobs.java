package com.dat.dateca.importacao.application;

import com.dat.dateca.importacao.domain.ImportStatus;
import com.dat.dateca.importacao.domain.ImportJob;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistência das importações e de seus rascunhos. */
public interface ImportJobs {
    Optional<ImportJob> findById(UUID id);

    /** Bloqueia a importação até o fim da transação em curso. */
    Optional<ImportJob> reservar(UUID id);

    <S extends ImportJob> S save(S job);

    <S extends ImportJob> S saveAndFlush(S job);

    List<ImportJob> findByCreatedByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long createdByUserId);

    List<ImportJob> findByStatusAndDeletedAtIsNullOrderByCreatedAt(ImportStatus status);

    List<ImportJob> findByProfessorIdOrderByDecididoEmDesc(Long professorId);
}
