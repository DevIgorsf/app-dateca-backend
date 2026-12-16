package com.dat.dateca.domain.question;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface QuestionAnswerResultRepository extends JpaRepository<QuestionAnswerResult, Long> {

    /** [id da questão avulsa, respostas, acertos] para calibrar a dificuldade. */
    @Query("select r.question.id, count(r), sum(case when r.correct = true then 1L else 0L end) "
            + "from QuestionAnswerResult r where r.question is not null group by r.question.id")
    List<Object[]> contarPorQuestaoAvulsa();
}
