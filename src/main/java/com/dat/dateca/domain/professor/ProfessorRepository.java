package com.dat.dateca.domain.professor;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfessorRepository extends JpaRepository<Professor, Long> {
    interface Opcao {
        Long getId();
        String getName();
    }

    java.util.List<Opcao> findAllByOrderByNameAscIdAsc();

    @org.springframework.data.jpa.repository.Query("""
            select p from professor p, Usuario u
            where p.usuarioId = u.id and u.login = :login and u.roles = com.dat.dateca.domain.user.RoleEnum.PROFESSOR
            """)
    Professor findByUserLogin(@org.springframework.data.repository.query.Param("login") String login);

    Professor findByUsuarioId(Long usuarioId);

    long count();

    Professor findByRegistrationNumber(String registrationNumber);
}
