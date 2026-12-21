package com.dat.dateca.exam.api;

import com.dat.dateca.exam.application.SegmentoDaProva;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** A rota é exclusiva de ADMIN em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
class SegmentoDaProvaController {
    private final SegmentoDaProva segmentos;

    record Destino(@NotNull Long segmentoId) {}

    @PutMapping("/prova/admin/{id}/segmento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mudar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid Destino destino) {
        segmentos.mudar(id, destino.segmentoId(), conta.contaId());
    }
}
