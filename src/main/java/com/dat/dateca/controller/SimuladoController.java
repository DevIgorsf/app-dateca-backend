package com.dat.dateca.controller;

import org.springframework.web.bind.annotation.ModelAttribute;
import com.dat.dateca.domain.simulado.FiltroSimulado;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.simulado.SimuladoDTO;
import com.dat.dateca.domain.simulado.SimuladoForm;
import com.dat.dateca.domain.simulado.SimuladoOpcoesDTO;
import com.dat.dateca.domain.simulado.SimuladoRascunhoDTO;
import com.dat.dateca.domain.simulado.SimuladoResumoDTO;
import com.dat.dateca.domain.simulado.SimuladoService;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Simulados de treino do aluno logado. Um simulado de outro aluno responde 404. */
@RestController
@RequestMapping("/simulado")
@RequiredArgsConstructor
public class SimuladoController {

    private final SimuladoService simuladoService;
    private final AlunosDaConta alunos;

    @GetMapping
    public List<SimuladoResumoDTO> listar(ContaAutenticada conta) {
        return simuladoService.listar(alunos.idDoAluno(conta));
    }

    @GetMapping("/opcoes")
    public SimuladoOpcoesDTO opcoes(ContaAutenticada conta, @ModelAttribute FiltroSimulado filtro) {
        return simuladoService.opcoes(alunos.idDoAluno(conta), filtro);
    }

    @PostMapping
    public ResponseEntity<SimuladoDTO> criar(ContaAutenticada conta, @RequestBody @Valid SimuladoForm form) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simuladoService.criar(form, alunos.idDoAluno(conta)));
    }

    @GetMapping("/{id}")
    public SimuladoDTO buscar(ContaAutenticada conta, @PathVariable UUID id) {
        return simuladoService.buscar(id, alunos.idDoAluno(conta));
    }

    @PutMapping("/{id}/respostas")
    public SimuladoRascunhoDTO salvarRascunho(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid ProvaRascunhoForm form) {
        return simuladoService.salvarRascunho(id, form, alunos.idDoAluno(conta));
    }

    @PostMapping("/{id}/finalizar")
    public SimuladoDTO finalizar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid ProvaRascunhoForm form) {
        return simuladoService.finalizar(id, form, alunos.idDoAluno(conta));
    }

    @PostMapping("/{id}/refazer")
    public ResponseEntity<SimuladoDTO> refazer(ContaAutenticada conta, @PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simuladoService.refazer(id, alunos.idDoAluno(conta)));
    }
}
