package com.dat.dateca.domain.gamificacao;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConquistaAlunoRepository extends JpaRepository<ConquistaAluno, ConquistaAluno.Chave> {

    List<ConquistaAluno> findByStudentId(UUID studentId);
}
