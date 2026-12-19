package com.dat.dateca.controller;

import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.turma.TurmaService;
import com.dat.dateca.domain.turma.TurmaService.*;
import com.dat.dateca.domain.user.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/turmas")
@RequiredArgsConstructor
public class TurmaController {
    private final TurmaService service;
    public record Convite(@NotNull LocalDate validade) {}
    public record Entrada(@NotNull UUID codigo) {}

    @GetMapping
    public List<Turma> listar(@AuthenticationPrincipal User u) { return service.listar(u); }

    @PostMapping
    public Turma criar(@AuthenticationPrincipal User u, @Valid @RequestBody Cadastro cadastro) {
        return service.criar(u,cadastro);
    }

    @GetMapping("/{id}")
    public Detalhe detalhe(@AuthenticationPrincipal User u, @PathVariable UUID id) { return service.detalhe(u,id); }

    @PutMapping("/{id}/arquivo")
    public void arquivar(@AuthenticationPrincipal User u, @PathVariable UUID id, @RequestParam boolean arquivada) {
        service.arquivar(u,id,arquivada);
    }

    @PostMapping("/{id}/convite")
    public void gerar(@AuthenticationPrincipal User u, @PathVariable UUID id, @Valid @RequestBody Convite convite) {
        service.convite(u,id,convite.validade());
    }

    @DeleteMapping("/{id}/convite")
    public void revogar(@AuthenticationPrincipal User u, @PathVariable UUID id) { service.convite(u,id,null); }

    @DeleteMapping("/{id}/alunos/{aluno}")
    public void remover(@AuthenticationPrincipal User u, @PathVariable UUID id, @PathVariable UUID aluno) {
        service.remover(u,id,aluno);
    }

    @PostMapping("/{id}/aplicacoes")
    public MontagemProvaService.Publicada publicar(@AuthenticationPrincipal User u, @PathVariable UUID id,
                                                   @Valid @RequestBody Publicacao pedido) {
        return service.publicar(u,id,pedido);
    }

    @PostMapping("/{id}/aplicacoes/{prova}/alunos/{aluno}")
    public void incluir(@AuthenticationPrincipal User u, @PathVariable UUID id, @PathVariable UUID prova,
                        @PathVariable UUID aluno) { service.ajustar(u,id,prova,aluno,false); }

    @DeleteMapping("/{id}/aplicacoes/{prova}/alunos/{aluno}")
    public void dispensar(@AuthenticationPrincipal User u, @PathVariable UUID id, @PathVariable UUID prova,
                          @PathVariable UUID aluno) { service.ajustar(u,id,prova,aluno,true); }

    @GetMapping("/minhas")
    public Painel minhas(@AuthenticationPrincipal User u) { return service.painel(u); }

    @PostMapping("/entrar")
    public void entrar(@AuthenticationPrincipal User u, @Valid @RequestBody Entrada entrada) {
        service.entrar(u,entrada.codigo());
    }

    @DeleteMapping("/{id}/matricula")
    public void sair(@AuthenticationPrincipal User u, @PathVariable UUID id) { service.sair(u,id); }
}
