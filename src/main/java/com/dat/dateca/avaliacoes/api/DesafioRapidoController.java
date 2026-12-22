package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.DesafioRapido;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Desafio rápido entre amigos. A rota é exclusiva de STUDENT em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
public class DesafioRapidoController {
    private final DesafioRapido desafios;

    @PostMapping("/prova/desafio-rapido")
    @ResponseStatus(HttpStatus.CREATED)
    public DesafioRapido.Criado criar(ContaAutenticada conta,
                                      @RequestBody(required = false) DesafioRapido.Pedido pedido) {
        return desafios.criar(conta, pedido);
    }
}
