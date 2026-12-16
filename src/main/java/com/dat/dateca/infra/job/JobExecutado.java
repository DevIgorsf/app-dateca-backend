package com.dat.dateca.infra.job;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Registro de um job que deve rodar uma única vez. Mapeado como entidade só para o Hibernate criar a
 * tabela quando o Flyway está desligado; a gravação é feita por {@link ExecucaoUnica}.
 */
@Entity
@Table(name = "job_executado")
@Getter
@NoArgsConstructor
public class JobExecutado {

    @Id
    @Column(length = 100)
    private String nome;

    @Column(name = "executado_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant executadoEm;
}
