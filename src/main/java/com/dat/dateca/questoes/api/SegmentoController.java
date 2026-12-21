package com.dat.dateca.questoes.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.application.GestaoDeSegmentos;
import com.dat.dateca.questoes.application.GestaoDeSegmentos.Edicao;
import com.dat.dateca.questoes.application.GestaoDeSegmentos.Evento;
import com.dat.dateca.questoes.application.GestaoDeSegmentos.Item;
import com.dat.dateca.questoes.domain.Segmento.Situacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Segmentos do banco de questões. A rota é exclusiva de ADMIN em SecurityConfigurations. */
@RestController
@RequestMapping("/segmentos")
@RequiredArgsConstructor
public class SegmentoController {
    private final GestaoDeSegmentos segmentos;

    public record Novo(@NotBlank @Size(max = 100) String nome, @Size(max = 300) String descricao,
                       @NotNull @Min(0) @Max(9999) Integer ordem) {}
    public record Mudanca(@NotBlank @Size(max = 100) String nome, @Size(max = 300) String descricao,
                          @NotNull @Min(0) @Max(9999) Integer ordem, @NotNull Situacao situacao,
                          @NotNull Long revisao) {}

    @GetMapping
    public List<Item> listar() {
        return segmentos.listar();
    }

    @GetMapping("/{id}/historico")
    public List<Evento> historico(@PathVariable long id) {
        return segmentos.historico(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Item criar(ContaAutenticada conta, @RequestBody @Valid Novo novo) {
        return segmentos.criar(novo.nome(), novo.descricao(), novo.ordem(), conta.contaId());
    }

    @PutMapping("/{id}")
    public Item editar(ContaAutenticada conta, @PathVariable long id, @RequestBody @Valid Mudanca m) {
        return segmentos.editar(id, new Edicao(m.nome(), m.descricao(), m.ordem(), m.situacao(), m.revisao()), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(ContaAutenticada conta, @PathVariable long id) {
        if (!segmentos.excluir(id, conta.contaId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
