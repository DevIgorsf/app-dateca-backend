package com.dat.dateca.acesso.domain;

import java.util.Arrays;
import java.util.List;

/**
 * Operações medidas pelos planos. O período é fixo por recurso, para que dois benefícios do mesmo recurso possam
 * ser comparados só pelo limite.
 */
public enum Recurso {
    SIMULADO(Publico.ALUNO, Janela.MES, "Simulados criados"),
    QUIZ(Publico.ALUNO, Janela.DIA, "Questões respondidas no quiz"),
    REVISAO(Publico.ALUNO, Janela.DIA, "Questões revisadas no caderno"),
    PROVA_COLEGAS(Publico.ALUNO, Janela.MES, "Provas e desafios criados"),
    PROVA_TURMA(Publico.PROFESSOR, Janela.MES, "Provas montadas para turmas"),
    TURMA(Publico.PROFESSOR, Janela.TOTAL, "Turmas criadas");

    private final Publico publico;
    private final Janela janela;
    private final String rotulo;

    Recurso(Publico publico, Janela janela, String rotulo) {
        this.publico = publico;
        this.janela = janela;
        this.rotulo = rotulo;
    }

    public Publico publico() { return publico; }
    public Janela janela() { return janela; }
    public String rotulo() { return rotulo; }

    public static List<Recurso> de(Publico publico) {
        return Arrays.stream(values()).filter(r -> r.publico == publico).toList();
    }
}
