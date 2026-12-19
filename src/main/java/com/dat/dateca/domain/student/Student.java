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

    public void vincular(com.dat.dateca.domain.user.User usuario) {
        if (usuarioId != null || usuario.getId() == null ||
                usuario.getRoles() != com.dat.dateca.domain.user.RoleEnum.STUDENT ||
                registrationNumber == null || !registrationNumber.toString().equals(usuario.getLogin())) {
            throw new IllegalStateException("Vínculo acadêmico inválido");
        }
        usuarioId = usuario.getId();
    }

    private String name;
    private String phone;
    private String email;
    private int semester;

    public Student(UUID id, Long registrationNumber, String name, String phone, String email, int semester, int points) {
        this(id, registrationNumber, null, name, phone, email, semester, points);
    }

    public Student(StudentCadastro studentCadastro) {
        this.registrationNumber = studentCadastro.registrationNumber();
        this.name = studentCadastro.name();
        this.phone = studentCadastro.phone();
        this.email = studentCadastro.email();
    }
    int points;

    public void addPontuacao(int key) {
        this.points += key;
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
