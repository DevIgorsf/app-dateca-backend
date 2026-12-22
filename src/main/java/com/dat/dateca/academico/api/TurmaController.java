package com.dat.dateca.academico.api;

import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.academico.contracts.TurmaDocente;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Cadastro e matrículas. O detalhe com aplicações e o painel do aluno ficam em Avaliações, sob o mesmo caminho. */
@RestController
@RequestMapping("/turmas")
@RequiredArgsConstructor
public class TurmaController {
    private final GestaoDeTurmas turmas;

    public record Convite(@NotNull LocalDate validade) {
    }

    public record Entrada(@NotNull UUID codigo) {
    }

    @GetMapping
    public List<TurmaDocente> listar(ContaAutenticada conta) {
        return turmas.listar(conta);
    }

    @GetMapping("/opcoes")
    public GestaoDeTurmas.Opcoes opcoes(ContaAutenticada conta) {
        return turmas.opcoes(conta);
    }

    /** Relatório do gestor. O detalhe de cada turma é o mesmo do docente, em {@code GET /turmas/{id}}. */
    @GetMapping("/instituicao")
    public List<GestaoDeTurmas.TurmaDaInstituicao> daInstituicao(ContaAutenticada conta) {
        return turmas.daInstituicao(conta);
    }

    @PostMapping
    public TurmaDocente criar(ContaAutenticada conta, @Valid @RequestBody GestaoDeTurmas.Cadastro cadastro) {
        return turmas.criar(conta, cadastro);
    }

    @PutMapping("/{id}/arquivo")
    public void arquivar(ContaAutenticada conta, @PathVariable UUID id, @RequestParam boolean arquivada) {
        turmas.arquivar(conta, id, arquivada);
    }

    @PostMapping("/{id}/convite")
    public void gerar(ContaAutenticada conta, @PathVariable UUID id, @Valid @RequestBody Convite convite) {
        turmas.convite(conta, id, convite.validade());
    }

    @DeleteMapping("/{id}/convite")
    public void revogar(ContaAutenticada conta, @PathVariable UUID id) {
        turmas.convite(conta, id, null);
    }

    @DeleteMapping("/{id}/alunos/{aluno}")
    public void remover(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID aluno) {
        turmas.remover(conta, id, aluno);
    }

    @PostMapping("/entrar")
    public void entrar(ContaAutenticada conta, @Valid @RequestBody Entrada entrada) {
        turmas.entrar(conta, entrada.codigo());
    }

    @DeleteMapping("/{id}/matricula")
    public void sair(ContaAutenticada conta, @PathVariable UUID id) {
        turmas.sair(conta, id);
    }
}
