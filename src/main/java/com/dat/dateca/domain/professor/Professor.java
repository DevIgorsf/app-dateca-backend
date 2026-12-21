package com.dat.dateca.domain.professor;

import com.dat.dateca.domain.course.Course;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;


@Table(name = "professors")
@Entity(name = "professor")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Professor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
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
    @ManyToMany
    List<Course> courseList;

    public Professor(ProfessorCreate professorCreate) {
        this.registrationNumber = professorCreate.registrationNumber();
        this.name = professorCreate.name();
        this.email = professorCreate.email();
        this.phone = professorCreate.phone();
    }

    public void updateProfessor(ProfessorUpdate professorUpdate) {
        if(professorUpdate.registrationNumber() != null) {
            this.registrationNumber = professorUpdate.registrationNumber();
        }
        if(professorUpdate.name() != null) {
            this.name = professorUpdate.name();
        }
        if(professorUpdate.email() != null) {
            this.email = professorUpdate.email();
        }
        if(professorUpdate.phone() != null) {
            this.phone = professorUpdate.phone();
        }
    }
}
