package com.dat.dateca.domain.gamificacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Quantas questões o aluno quer responder por semana (segunda a domingo, em Brasília). */
@Entity
@Table(name = "meta_semanal")
@Getter
@NoArgsConstructor
public class MetaSemanal {

    public static final int PADRAO = 30;
    public static final int MINIMO = 5;
    public static final int MAXIMO = 1000;

    @Id
    @Column(name = "student_id")
    private UUID studentId;

    @Column(nullable = false)
    private int questoes;

    @Column(name = "atualizada_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant atualizadaEm;

    public MetaSemanal(UUID studentId, int questoes, Instant agora) {
        this.studentId = studentId;
        definir(questoes, agora);
    }

    public void definir(int questoes, Instant agora) {
        this.questoes = questoes;
        this.atualizadaEm = agora;
    }
}
