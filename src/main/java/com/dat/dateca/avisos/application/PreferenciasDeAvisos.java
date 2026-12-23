package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.Preferencias;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** O que cada destinatário escolheu receber. Vale para a central e para o celular. */
@Service
@RequiredArgsConstructor
public class PreferenciasDeAvisos {
    private final RegistroPreferencias registro;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Preferencias de(Destinatario destinatario) {
        return Preferencias.de(destinatario, registro.silenciadas(destinatario));
    }

    @Transactional
    public Preferencias alterar(Destinatario destinatario, Categoria categoria, boolean ligada) {
        var atuais = Preferencias.de(destinatario, registro.silenciadas(destinatario));
        var novas = atuais.alterar(categoria, ligada);
        if (!novas.equals(atuais)) registro.salvar(destinatario, novas.silenciadas(), clock.instant());
        return novas;
    }
}
