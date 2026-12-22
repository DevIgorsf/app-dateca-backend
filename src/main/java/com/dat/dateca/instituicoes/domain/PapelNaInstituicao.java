package com.dat.dateca.instituicoes.domain;

/** Como a pessoa participa da instituição. Professores e alunos ocupam vagas do contrato; gestores, não. */
public enum PapelNaInstituicao {
    GESTOR("gestor"), PROFESSOR("professor"), ALUNO("aluno");

    private final String rotulo;

    PapelNaInstituicao(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }

    public boolean ocupaVaga() {
        return this != GESTOR;
    }
}
