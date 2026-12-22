package com.dat.dateca.instituicoes.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao.Pessoas;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Área do gestor: a própria instituição. Exclusivo de GESTOR em SecurityConfigurations. */
@RestController
@RequestMapping("/gestao")
@RequiredArgsConstructor
public class GestaoController {
    private final PessoasDaInstituicao pessoas;

    public record NovoConvite(@NotBlank @Size(max = 254) String email, @NotNull PapelNaInstituicao papel) {}

    @GetMapping
    public Pessoas pessoas(ContaAutenticada conta) {
        return pessoas.pessoas(pessoas.instituicaoDoGestor(conta)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/convites")
    public Pessoas convidar(ContaAutenticada conta, @RequestBody @Valid NovoConvite c) {
        return pessoas.convidar(pessoas.instituicaoDoGestor(conta), c.email(), c.papel(), conta.contaId()).orElseThrow();
    }

    @PostMapping("/convites/{convite}/cancelar")
    public Pessoas cancelar(ContaAutenticada conta, @PathVariable long convite) {
        return pessoas.cancelar(pessoas.instituicaoDoGestor(conta), convite, conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/membros/{membro}/remover")
    public Pessoas remover(ContaAutenticada conta, @PathVariable long membro) {
        return pessoas.remover(pessoas.instituicaoDoGestor(conta), membro, conta.contaId(), true)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
