package com.dat.dateca.importacao.application;

import com.dat.dateca.importacao.domain.ImportJob;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistência das importações e de seus rascunhos. */
public interface ImportJobs {
    Optional<ImportJob> findById(UUID id);

    <S extends ImportJob> S save(S job);

    <S extends ImportJob> S saveAndFlush(S job);

    boolean existsByIdAndCreatedByUserIdAndDeletedAtIsNull(UUID id, Long createdByUserId);

    List<ImportJob> findByCreatedByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long createdByUserId);
}
