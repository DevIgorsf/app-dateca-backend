package com.dat.dateca.exam.infrastructure.persistence;

import com.dat.dateca.exam.domain.Exam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExamRepository extends JpaRepository<Exam, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Exam> findLockedById(UUID id);

    Page<Exam> findAllByOrderByPublishedAtDesc(Pageable pageable);
}
