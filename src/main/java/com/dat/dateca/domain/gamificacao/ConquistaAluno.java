package com.dat.dateca.domain.gamificacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Conquista desbloqueada. Gravada só uma vez por aluno (chave primária), com a data do desbloqueio. */
@Entity
@Table(name = "conquista_aluno")
@IdClass(ConquistaAluno.Chave.class)
@Getter
@NoArgsConstructor
public class ConquistaAluno {

    @Id
    @Column(name = "student_id")
    private UUID studentId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "codigo", length = 40, columnDefinition = "VARCHAR(40)")
    private Conquista codigo;

    @Column(name = "desbloqueada_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant desbloqueadaEm;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Chave implements Serializable {
        private UUID studentId;
        private Conquista codigo;
    }
}
