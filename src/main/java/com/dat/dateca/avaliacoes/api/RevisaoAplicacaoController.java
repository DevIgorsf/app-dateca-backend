package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.RevisaoAplicacao;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Decisões sobre questões já aplicadas. O caminho é o do banco editorial, onde o relato é aberto. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/questao/editorial")
public class RevisaoAplicacaoController {
    private final RevisaoAplicacao revisoes;

    @PostMapping("/revisoes/{id}/simular")
    public RevisaoAplicacao.Previa simular(ContaAutenticada conta, @PathVariable long id,
                                           @Valid @RequestBody RevisaoAplicacao.Proposta proposta) {
        return revisoes.simular(conta, id, proposta);
    }

    @PostMapping("/revisoes/{id}/publicar")
    public void publicar(ContaAutenticada conta, @PathVariable long id,
                         @Valid @RequestBody RevisaoAplicacao.Previa previa) {
        revisoes.publicar(conta, id, previa);
    }

    @GetMapping("/historico")
    public List<RevisaoAplicacao.DecisaoDocente> historico(ContaAutenticada conta) {
        return revisoes.historico(conta);
    }

    @GetMapping("/minhas-revisoes")
    public List<RevisaoAplicacao.Historico> minhas(ContaAutenticada conta) {
        return revisoes.minhas(conta);
    }
}
