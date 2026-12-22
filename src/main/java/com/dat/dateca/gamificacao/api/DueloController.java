package com.dat.dateca.gamificacao.api;

import com.dat.dateca.gamificacao.application.DueloAoVivo;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Pedido;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Tela;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Duelo ao vivo entre amigos. As telas consultam {@code /duelos/atual} a cada segundo. Rotas de STUDENT. */
@RestController
@RequestMapping("/duelos")
@RequiredArgsConstructor
@Validated
public class DueloController {
    private final DueloAoVivo duelos;

    public record Resposta(@NotNull Integer numero, String alternativa) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Tela desafiar(ContaAutenticada conta, @RequestBody Pedido pedido) {
        return duelos.desafiar(conta, pedido);
    }

    /** Sem duelo aberto nem terminado há pouco, responde 204. */
    @GetMapping("/atual")
    public ResponseEntity<Tela> atual(ContaAutenticada conta) {
        return duelos.atual(conta).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{id}/aceitar")
    public Tela aceitar(ContaAutenticada conta, @PathVariable UUID id) {
        return duelos.aceitar(conta, id);
    }

    @PostMapping("/{id}/recusar")
    public Tela recusar(ContaAutenticada conta, @PathVariable UUID id) {
        return duelos.recusar(conta, id);
    }

    @PostMapping("/{id}/cancelar")
    public Tela cancelar(ContaAutenticada conta, @PathVariable UUID id) {
        return duelos.cancelar(conta, id);
    }

    @PostMapping("/{id}/responder")
    public Tela responder(ContaAutenticada conta, @PathVariable UUID id,
                          @RequestBody @jakarta.validation.Valid Resposta resposta) {
        return duelos.responder(conta, id, resposta.numero(), resposta.alternativa());
    }
}
