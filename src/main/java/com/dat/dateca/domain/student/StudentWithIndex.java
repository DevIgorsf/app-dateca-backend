package com.dat.dateca.domain.student;

/** O ranking não expõe o cadastro do aluno nem os identificadores internos. */
public record StudentWithIndex(Resumo student, int index) {
    public record Resumo(String name, int points) {}

    public StudentWithIndex(Student student, int index) {
        this(new Resumo(student.getName(), student.getPoints()), index);
    }
}
