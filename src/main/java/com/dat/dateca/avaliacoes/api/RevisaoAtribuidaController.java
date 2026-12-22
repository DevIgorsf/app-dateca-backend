package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.RevisaoAtribuida;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Revisão atribuída a partir de uma prova aplicada. Rotas de ADMIN e PROFESSOR, como as demais da turma. */
@RestController
@RequiredArgsConstructor
public class RevisaoAtribuidaController {
    private final RevisaoAtribuida revisoes;

    @GetMapping("/turmas/{id}/aplicacoes/{prova}/topicos")
    public RevisaoAtribuida.Analise topicos(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID prova) {
        return revisoes.topicos(conta, id, prova);
    }

    @PostMapping("/turmas/{id}/aplicacoes/{prova}/revisao")
    @ResponseStatus(HttpStatus.CREATED)
    public RevisaoAtribuida.Enviada enviar(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID prova,
                                           @Valid @RequestBody RevisaoAtribuida.Pedido pedido) {
        return revisoes.enviar(conta, id, prova, pedido);
    }
}
