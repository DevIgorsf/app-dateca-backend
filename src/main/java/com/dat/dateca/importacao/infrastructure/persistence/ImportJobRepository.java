package com.dat.dateca.importacao.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import com.dat.dateca.importacao.application.ImportJobs;
import com.dat.dateca.importacao.domain.ImportJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImportJobRepository extends JpaRepository<ImportJob, UUID>, ImportJobs {

    // Redeclarados porque JpaRepository e a porta definem as mesmas operações.
    @Override
    Optional<ImportJob> findById(UUID id);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from ImportJob j where j.id = :id")
    Optional<ImportJob> reservar(UUID id);

    @Override
    <S extends ImportJob> S save(S job);

    @Override
    <S extends ImportJob> S saveAndFlush(S job);

    List<ImportJob> findByCreatedByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long createdByUserId);
}
