package com.dat.dateca.instituicoes.domain;

/** O servidor de e-mail não aceitou o convite. Nada é gravado. */
public class EnvioIndisponivel extends RuntimeException {
    public EnvioIndisponivel() {
        super("Não foi possível enviar o e-mail do convite. Tente de novo em alguns minutos.");
    }
}
