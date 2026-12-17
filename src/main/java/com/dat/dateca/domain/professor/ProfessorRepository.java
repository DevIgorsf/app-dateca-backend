package com.dat.dateca.domain.professor;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfessorRepository extends JpaRepository<Professor, Long> {
    interface Opcao {
        Long getId();
        String getName();
    }

    java.util.List<Opcao> findAllByOrderByNameAscIdAsc();

    long count();

    Professor findByRegistrationNumber(String registrationNumber);
}
