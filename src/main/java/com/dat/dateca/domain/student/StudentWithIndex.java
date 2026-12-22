package com.dat.dateca.domain.student;

/** O ranking não expõe o cadastro do aluno nem os identificadores internos. {@code voce} marca o próprio aluno. */
public record StudentWithIndex(Resumo student, int index) {
    public record Resumo(String name, int points, boolean voce) {}

    public StudentWithIndex(Student student, int index, boolean voce) {
        this(new Resumo(student.getName(), student.getPoints(), voce), index);
    }
}
