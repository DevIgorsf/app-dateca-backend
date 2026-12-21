package com.dat.dateca.importacao.api;

import com.dat.dateca.importacao.application.EdicaoProvaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Cria a atividade de um exame do acervo a partir da importação original. */
@RestController
@RequiredArgsConstructor
class AtividadeDoExameController {
    private final EdicaoProvaService edicao;

    @PostMapping("/exames/{id}/atividade")
    Map<String, UUID> disponibilizar(@PathVariable UUID id) {
        return Map.of("provaId", edicao.disponibilizar(id));
    }
}
