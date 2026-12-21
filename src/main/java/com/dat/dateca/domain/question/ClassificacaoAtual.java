package com.dat.dateca.domain.question;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Subselect;

import java.util.UUID;

/** Leitura por questão, sem gravar rótulos novos nas séries históricas. */
@Entity
@Immutable
@Subselect("select * from tax_questao")
@Getter
public class ClassificacaoAtual {
    @Id private UUID id;
    private long versao;
    private String topico;
    private String disciplina;
    private String especialidade;
    private String assunto;
    private Long disciplinaId;
    private Long especialidadeId;
    private Long assuntoId;
}
