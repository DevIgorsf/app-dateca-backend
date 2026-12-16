package com.dat.dateca.domain.prova;

import com.dat.dateca.exam.domain.ExamQuestion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProvaQuestao {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prova_id", nullable = false)
    private Prova prova;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String statement;

    @Column(columnDefinition = "TEXT")
    private String alternativeA;

    @Column(columnDefinition = "TEXT")
    private String alternativeB;

    @Column(columnDefinition = "TEXT")
    private String alternativeC;

    @Column(columnDefinition = "TEXT")
    private String alternativeD;

    @Column(columnDefinition = "TEXT")
    private String alternativeE;

    private Character correctAnswer;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String comment;

    private int ordem;

    @ManyToOne(fetch = FetchType.LAZY)
    private ExamQuestion origem;

    public boolean possuiAlternativa(char letra) {
        String texto = switch (Character.toUpperCase(letra)) {
            case 'A' -> alternativeA;
            case 'B' -> alternativeB;
            case 'C' -> alternativeC;
            case 'D' -> alternativeD;
            case 'E' -> alternativeE;
            default -> null;
        };
        return texto != null && !texto.isBlank();
    }

    /** Uma resposta em branco ({@code null}) conta como erro. */
    public boolean acertou(Character escolhida) {
        return escolhida != null && correctAnswer != null
                && Character.toUpperCase(correctAnswer) == Character.toUpperCase(escolhida);
    }

    public void vincularOrigem(ExamQuestion origem) {
        this.origem = origem;
    }

    public ProvaQuestao(Prova prova, ProvaQuestaoForm form, int ordem) {
        this.prova = prova;
        this.statement = form.statement();
        this.alternativeA = form.alternativeA();
        this.alternativeB = form.alternativeB();
        this.alternativeC = form.alternativeC();
        this.alternativeD = form.alternativeD();
        this.alternativeE = form.alternativeE();
        this.correctAnswer = form.correctAnswer();
        this.comment = form.comment();
        this.ordem = ordem;
    }
}
