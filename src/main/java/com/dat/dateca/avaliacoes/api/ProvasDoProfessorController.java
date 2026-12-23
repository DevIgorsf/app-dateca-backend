package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.ProvasDoProfessor;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Provas do professor autenticado. A rota é exclusiva de PROFESSOR em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
class ProvasDoProfessorController {
    private final ProvasDoProfessor provas;

    @GetMapping("/prova/professor")
    List<ProvasDoProfessor.Item> listar(ContaAutenticada conta) {
        return provas.listar(conta);
    }

    @GetMapping("/prova/professor/{id}/composicao")
    ProvasDoProfessor.Composicao composicao(ContaAutenticada conta, @PathVariable UUID id) {
        return provas.composicao(conta, id);
    }
}
