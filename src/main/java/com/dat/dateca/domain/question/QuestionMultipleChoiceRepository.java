package com.dat.dateca.domain.question;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;


public interface QuestionMultipleChoiceRepository extends JpaRepository<QuestionMultipleChoice, Long> {

    long count();

    Page<QuestionMultipleChoice> findByProfessorCreate_UsuarioId(Long conta, Pageable pedido);
}
