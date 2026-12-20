package com.dat.dateca.comunicacao.infrastructure;

import com.dat.dateca.comunicacao.contracts.Email;
import com.dat.dateca.comunicacao.contracts.EntregaEmail;
import com.dat.dateca.domain.email.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EntregaEmailSmtp implements EntregaEmail {
    private final EmailService smtp;

    @Override
    public void enviar(Email email) {
        smtp.sendSimpleMessage(email.destino(), email.assunto(), email.corpo());
    }
}
