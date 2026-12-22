package com.dat.dateca.academico.contracts;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Turma. {@code convite} e {@code validade} são nulos sem convite aberto e nas visões do aluno e do gestor.
 * {@code instituicao} e {@code nomeDaInstituicao} são nulos na turma do próprio professor.
 */
public record TurmaDocente(UUID id, String nome, String disciplina, String periodo, boolean ativa,
                           String convite, LocalDate validade, Long instituicao, String nomeDaInstituicao) {
    public TurmaDocente comInstituicao(String nome) {
        return new TurmaDocente(id, this.nome, disciplina, periodo, ativa, convite, validade, instituicao, nome);
    }

    public TurmaDocente semConvite() {
        return new TurmaDocente(id, nome, disciplina, periodo, ativa, null, null, instituicao, nomeDaInstituicao);
    }
}
