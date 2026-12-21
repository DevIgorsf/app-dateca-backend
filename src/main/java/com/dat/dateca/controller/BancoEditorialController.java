package com.dat.dateca.controller;

import com.dat.dateca.domain.question.BancoEditorialService;
import com.dat.dateca.domain.question.BancoEditorialService.*;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/questao/editorial")
public class BancoEditorialController {
    private final BancoEditorialService service;

    public record Edicao(@NotEmpty @Size(max=100) List<@NotBlank @Size(max=36) String> ids,
                         @Valid @NotNull Ficha ficha, boolean lote) {}
    public record Consulta(@NotBlank @Size(max=65535) String texto, String ignorar) {}

    @PutMapping
    public void editar(ContaAutenticada user, @Valid @RequestBody Edicao edicao) {
        service.salvar(user,edicao.ids(),edicao.ficha(),edicao.lote());
    }

    @PostMapping("/semelhantes")
    public List<Candidato> semelhantes(ContaAutenticada user, @Valid @RequestBody Consulta busca) {
        return service.semelhantes(user,busca.texto(),busca.ignorar() == null ? "" : busca.ignorar());
    }

    @PostMapping("/{id}/relatar")
    public void relatar(ContaAutenticada user, @PathVariable String id, @RequestBody @Valid Relato relato) {
        service.relatar(user,id,relato);
    }

    @GetMapping("/revisoes")
    public List<Registro> listar(ContaAutenticada user, @RequestParam String estado) {
        return service.fila(user,estado);
    }

    @PutMapping("/revisoes/{id}")
    public void decidir(ContaAutenticada user, @PathVariable long id, @RequestBody @Valid Decisao decisao) {
        service.decidir(user,id,decisao);
    }
}
