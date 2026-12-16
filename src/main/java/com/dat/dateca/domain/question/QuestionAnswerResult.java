package com.dat.dateca.domain.question;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.NoArgsConstructor;

@Entity
@NoArgsConstructor
public class QuestionAnswerResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne
    @JoinColumn(name = "question_id", referencedColumnName = "id")
    private Question question;

    // A edição da prova pode substituir as questões sem apagar o histórico do quiz.
    private UUID provaQuestaoId;
    private boolean correct;

    public QuestionAnswerResult(UUID provaQuestaoId, boolean correct) {
        this.provaQuestaoId = provaQuestaoId;
        this.correct = correct;
    }

    public QuestionAnswerResult(Question question, boolean correct) {
        this.question = question;
        this.correct = correct;
    }

    public boolean getCorrect() {
        return this.correct;
    }
}
