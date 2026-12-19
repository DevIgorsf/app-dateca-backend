package com.dat.dateca.domain.course;

import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorDTO;
import com.dat.dateca.domain.question.Question;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@NoArgsConstructor
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String code;
    String name;
    int semester;
    @org.hibernate.annotations.BatchSize(size = 100)
    @ManyToMany
    List<Professor> professorList;
    @OneToMany(mappedBy="course")
    List<Question> questionList;

    public Course(CourseForm courseForm) {
        this.code = courseForm.code();
        this.name = courseForm.name();
        this.semester = courseForm.semester();
        this.professorList = courseForm.professorList() == null ? new ArrayList<>() : new ArrayList<>(courseForm.professorList());
    }

    public void updateCourse(CourseUpdate courseUpdate) {
        if(courseUpdate.code() != null) {
            this.code = courseUpdate.code();
        }
        if(courseUpdate.name() != null) {
            this.name = courseUpdate.name();
        }
        // Semestre não informado chega como 0 (int): só valores positivos atualizam.
        if(courseUpdate.semester() > 0) {
            this.semester = courseUpdate.semester();
        }
        if(courseUpdate.professorList() != null && !courseUpdate.professorList().isEmpty()) {
            this.professorList = new ArrayList<>(courseUpdate.professorList());
        }
    }

    public List<ProfessorDTO> getProfessorListDTO() {
        return getProfessorList().stream().map(p -> new ProfessorDTO(p.getId(), null, p.getName(), null, null)).toList();
    }
}
