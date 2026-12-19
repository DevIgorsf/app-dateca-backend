package com.dat.dateca.controller;

import com.dat.dateca.domain.question.TaxonomiaService;
import com.dat.dateca.domain.question.TaxonomiaService.*;
import com.dat.dateca.domain.user.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/taxonomia")
public class TaxonomiaController {
    private final TaxonomiaService service;
    public record Nome(@NotBlank @Size(max=100) String nome, boolean principal) {}

    @GetMapping
    public Catalogo catalogo(@AuthenticationPrincipal User user) { return service.catalogo(user); }

    @PostMapping
    public void criar(@AuthenticationPrincipal User user, @RequestBody @Valid Cadastro cadastro) {
        service.criar(user,cadastro);
    }

    @PostMapping("/{id}/nomes")
    public void nome(@AuthenticationPrincipal User user,@PathVariable long id,@RequestBody @Valid Nome nome) {
        service.nome(user,id,nome.nome(),nome.principal());
    }

    @GetMapping("/simular")
    public Mescla simular(@AuthenticationPrincipal User user,@RequestParam long origem,@RequestParam long destino) {
        return service.simular(user,origem,destino);
    }

    @PostMapping("/mesclar")
    public void mesclar(@AuthenticationPrincipal User user,@RequestBody Mescla previa) {
        service.mesclar(user,previa);
    }
}
