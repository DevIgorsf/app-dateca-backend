package com.dat.dateca.acesso.api;

import com.dat.dateca.acesso.application.AcompanhamentoDoPiloto;
import com.dat.dateca.acesso.application.AcompanhamentoDoPiloto.Painel;
import com.dat.dateca.acesso.application.AcompanhamentoDoPiloto.Pesquisa;
import com.dat.dateca.acesso.application.RegistroPiloto.Faixa;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/** Piloto da M5. A pesquisa é do aluno; o painel e as faixas são exclusivos de ADMIN em SecurityConfigurations. */
@RestController
@RequestMapping("/piloto")
@RequiredArgsConstructor
public class PilotoController {
    private final AcompanhamentoDoPiloto piloto;

    public record Resposta(Long faixa, @Size(max = 500) String comentario) {}
    public record Faixas(@NotNull @Size(max = 10) List<@NotNull String> rotulos) {}

    @GetMapping("/pesquisa")
    public Pesquisa pesquisa(ContaAutenticada conta) {
        return piloto.pesquisa(conta);
    }

    @PostMapping("/pesquisa")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void responder(ContaAutenticada conta, @RequestBody @Valid Resposta resposta) {
        piloto.responder(conta, resposta.faixa(), resposta.comentario());
    }

    @GetMapping("/painel")
    public Painel painel() {
        return piloto.painel();
    }

    @PutMapping("/faixas")
    public List<Faixa> faixas(@RequestBody @Valid Faixas faixas) {
        return piloto.substituirFaixas(faixas.rotulos());
    }

    @ExceptionHandler(ConflitoDeAcesso.class)
    ResponseEntity<StandardError> conflito(ConflitoDeAcesso e, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new StandardError(LocalDateTime.now(), 409,
                "Conflict", e.getMessage(), request.getRequestURI()));
    }
}
