package com.dat.dateca.domain.student;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Student {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(unique = true)
    private Long registrationNumber;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @jakarta.persistence.Column(name = "usuario_id", unique = true)
    private Long usuarioId;

    /** Vincula o perfil à conta criada para ele. O vínculo não pode ser trocado. */
    public void vincular(long contaId) {
        if (usuarioId != null || registrationNumber == null) {
            throw new IllegalStateException("Vínculo acadêmico inválido");
        }
        usuarioId = contaId;
    }

    private String name;
    private String phone;
    private String email;
    private int semester;

    public Student(UUID id, Long registrationNumber, String name, String phone, String email, int semester, int points) {
        this(id, registrationNumber, null, name, phone, email, semester, points, false);
    }

    public Student(StudentCadastro studentCadastro) {
        this.registrationNumber = studentCadastro.registrationNumber();
        this.name = studentCadastro.name();
        this.phone = studentCadastro.phone();
        this.email = studentCadastro.email();
    }
    int points;

    /** Fora dos rankings vistos por outros alunos. O próprio aluno continua vendo a posição dele. */
    @jakarta.persistence.Column(name = "ranking_oculto", nullable = false)
    private boolean rankingOculto;

    public void addPontuacao(int key) {
        this.points += key;
    }

    public void aparecerNoRanking(boolean aparecer) {
        this.rankingOculto = !aparecer;
    }

    public void update(StudentCadastro studentCadastro) {
        this.name = studentCadastro.name();
        this.email = studentCadastro.email();
        this.phone = studentCadastro.phone();
    }

//    List<Question> questionList;
//    List<Course> courseList;
//    List<Student> friends;

}
