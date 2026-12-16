package com.dat.dateca.controller;

import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.simulado.SimuladoDTO;
import com.dat.dateca.domain.simulado.SimuladoForm;
import com.dat.dateca.domain.simulado.SimuladoOpcoesDTO;
import com.dat.dateca.domain.simulado.SimuladoRascunhoDTO;
import com.dat.dateca.domain.simulado.SimuladoResumoDTO;
import com.dat.dateca.domain.simulado.SimuladoService;
import com.dat.dateca.domain.student.StudentService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Simulados de treino do aluno logado. Um simulado de outro aluno responde 404. */
@RestController
@RequestMapping("/simulado")
@RequiredArgsConstructor
public class SimuladoController {

    private final SimuladoService simuladoService;
    private final StudentService studentService;

    @GetMapping
    public List<SimuladoResumoDTO> listar() {
        return simuladoService.listar(studentService.getAuthenticatedStudent());
    }

    @GetMapping("/opcoes")
    public SimuladoOpcoesDTO opcoes(@RequestParam(required = false) String disciplina) {
        return simuladoService.opcoes(studentService.getAuthenticatedStudent(), disciplina);
    }

    @PostMapping
    public ResponseEntity<SimuladoDTO> criar(@RequestBody @Valid SimuladoForm form) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simuladoService.criar(form, studentService.getAuthenticatedStudent()));
    }

    @GetMapping("/{id}")
    public SimuladoDTO buscar(@PathVariable UUID id) {
        return simuladoService.buscar(id, studentService.getAuthenticatedStudent());
    }

    @PutMapping("/{id}/respostas")
    public SimuladoRascunhoDTO salvarRascunho(@PathVariable UUID id, @RequestBody @Valid ProvaRascunhoForm form) {
        return simuladoService.salvarRascunho(id, form, studentService.getAuthenticatedStudent());
    }

    @PostMapping("/{id}/finalizar")
    public SimuladoDTO finalizar(@PathVariable UUID id, @RequestBody @Valid ProvaRascunhoForm form) {
        return simuladoService.finalizar(id, form, studentService.getAuthenticatedStudent());
    }

    @PostMapping("/{id}/refazer")
    public ResponseEntity<SimuladoDTO> refazer(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(simuladoService.refazer(id, studentService.getAuthenticatedStudent()));
    }
}
