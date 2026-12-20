package com.dat.dateca.identidade.application;

import com.dat.dateca.domain.user.User;

/** Emite um link de uso único e o envia ao destino informado. Uma falha de envio deve reverter a emissão. */
public interface EnvioDeLinks {
    void enviarLink(User conta, String destino, boolean convite);
}
