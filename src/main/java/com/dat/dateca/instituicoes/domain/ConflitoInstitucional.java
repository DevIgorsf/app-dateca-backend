package com.dat.dateca.instituicoes.domain;

/** A mudança não cabe no estado atual da instituição ou do contrato. A mensagem é mostrada ao administrador. */
public class ConflitoInstitucional extends RuntimeException {
    public ConflitoInstitucional(String motivo) {
        super(motivo);
    }
}
