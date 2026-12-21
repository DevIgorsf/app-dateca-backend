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
    private boolean anulada;

    public void corrigirGabarito(Character alternativa) {
        anulada = alternativa == null;
        correctAnswer = alternativa;
    }

    @Lob
    @Column(columnDefinition = "TEXT")
    private String comment;

    private int ordem;

    @ManyToOne(fetch = FetchType.LAZY)
    private ExamQuestion origem;

    @jakarta.persistence.ElementCollection
    @jakarta.persistence.CollectionTable(name = "prova_questao_imagem", joinColumns = @JoinColumn(name = "questao_id"))
    @jakarta.persistence.OrderColumn(name = "ordem")
    @Lob
    @Column(name = "imagem", columnDefinition = "LONGBLOB")
    private java.util.List<byte[]> imagens = new java.util.ArrayList<>();

    public String alternativa(char letra) {
        return switch (Character.toUpperCase(letra)) {
            case 'A' -> alternativeA;
            case 'B' -> alternativeB;
            case 'C' -> alternativeC;
            case 'D' -> alternativeD;
            case 'E' -> alternativeE;
            default -> null;
        };
    }

    public boolean possuiAlternativa(char letra) {
        String texto = alternativa(letra);
        return texto != null && !texto.isBlank();
    }

    /** A anulação concede o ponto inclusive a quem deixou em branco. */
    public boolean acertou(Character escolhida) {
        return anulada || escolhida != null && correctAnswer != null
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

    public static final String SEM_TOPICO = "Sem tópico";

    /** Tópico da questão importada; senão a disciplina da prova; senão {@value #SEM_TOPICO}. */
    public String topico() {
        // Getters, e não campos: esta instância pode ser um proxy preguiçoso do Hibernate.
        String topico = getOrigem() != null ? limparTopico(getOrigem().getTopic()) : null;
        if (topico == null) {
            topico = limparTopico(getProva().getDisciplina());
        }
        return topico != null ? topico : SEM_TOPICO;
    }

    private static String limparTopico(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.strip().replaceAll("\\s+", " ");
        if (limpo.isEmpty()) {
            return null;
        }
        return limpo.length() > 255 ? limpo.substring(0, 255) : limpo;
    }
}
