package com.dat.dateca.instituicoes.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.infra.exception.StandardError;
import com.dat.dateca.instituicoes.application.GestaoDeInstituicoes;
import com.dat.dateca.instituicoes.application.GestaoDeInstituicoes.Ficha;
import com.dat.dateca.instituicoes.application.GestaoDeInstituicoes.Item;
import com.dat.dateca.instituicoes.application.GestaoDeInstituicoes.Pedido;
import com.dat.dateca.instituicoes.domain.ConflitoInstitucional;
import com.dat.dateca.instituicoes.domain.Instituicao;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

/** Instituições e contratos institucionais. Exclusivo de ADMIN em SecurityConfigurations. */
@RestController
@RequestMapping("/instituicoes")
@RequiredArgsConstructor
public class InstituicaoController {
    private final GestaoDeInstituicoes instituicoes;

    public record Nova(@NotBlank @Size(max = 120) String nome, @Size(max = 20) String documento) {}
    public record Mudanca(@NotBlank @Size(max = 120) String nome, @Size(max = 20) String documento, @NotNull Instituicao.Situacao situacao) {}
    public record ContratoPedido(@NotNull LocalDate inicio, @NotNull LocalDate fim, @NotNull @Min(0) Integer vagasProfessor,
                                 @NotNull @Min(0) Integer vagasAluno, @NotNull @Size(max = 100) List<@NotNull Long> segmentos,
                                 @Size(max = 300) String observacao) {}
    public record Encerramento(@NotBlank @Size(max = 300) String motivo) {}

    @GetMapping
    public List<Item> listar() {
        return instituicoes.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Ficha criar(ContaAutenticada conta, @RequestBody @Valid Nova nova) {
        return instituicoes.criar(nova.nome(), nova.documento(), conta.contaId());
    }

    @GetMapping("/{id}")
    public Ficha ficha(@PathVariable long id) {
        return instituicoes.ficha(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PutMapping("/{id}")
    public Ficha editar(ContaAutenticada conta, @PathVariable long id, @RequestBody @Valid Mudanca m) {
        return instituicoes.editar(id, m.nome(), m.documento(), m.situacao(), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/{id}/contratos")
    public Ficha contratar(ContaAutenticada conta, @PathVariable long id, @RequestBody @Valid ContratoPedido p) {
        return instituicoes.novoContrato(id, pedido(p), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PutMapping("/{id}/contratos/{contrato}")
    public Ficha editarContrato(ContaAutenticada conta, @PathVariable long id, @PathVariable long contrato,
                                @RequestBody @Valid ContratoPedido p) {
        return instituicoes.editarContrato(id, contrato, pedido(p), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/{id}/contratos/{contrato}/encerrar")
    public Ficha encerrar(ContaAutenticada conta, @PathVariable long id, @PathVariable long contrato,
                          @RequestBody @Valid Encerramento pedido) {
        return instituicoes.encerrar(id, contrato, pedido.motivo(), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static Pedido pedido(ContratoPedido p) {
        return new Pedido(p.inicio(), p.fim(), p.vagasProfessor(), p.vagasAluno(), new HashSet<>(p.segmentos()), p.observacao());
    }

    @ExceptionHandler(ConflitoInstitucional.class)
    ResponseEntity<StandardError> conflito(ConflitoInstitucional e, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new StandardError(LocalDateTime.now(), 409,
                "Conflict", e.getMessage(), request.getRequestURI()));
    }
}
