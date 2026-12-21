package com.dat.dateca.importacao.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.importacao.application.RascunhosDeProfessores;
import com.dat.dateca.importacao.domain.DestinoRascunho;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/importacao")
class RascunhosDeProfessoresController {
    private final RascunhosDeProfessores rascunhos;

    record Decisao(@NotNull DestinoRascunho destino, Boolean autorizado, @Size(max = 300) String observacao) {}

    @GetMapping("/professores")
    List<RascunhosDeProfessores.Pendente> pendentes() {
        return rascunhos.pendentes();
    }

    @PutMapping("/professores/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decidir(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid Decisao decisao) {
        rascunhos.decidir(conta.contaId(), id, decisao.destino(), Boolean.TRUE.equals(decisao.autorizado()), decisao.observacao());
    }

    /** Situação dos rascunhos do próprio professor, só para consulta. */
    @GetMapping("/meus-rascunhos")
    List<RascunhosDeProfessores.Proprio> meus(ContaAutenticada conta) {
        return rascunhos.doProfessor(conta.contaId());
    }
}
