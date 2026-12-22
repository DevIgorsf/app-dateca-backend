package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.CoberturaDoBanco;
import com.dat.dateca.avaliacoes.application.CoberturaDoBanco.Cobertura;
import com.dat.dateca.avaliacoes.application.CoberturaDoBanco.Estado;
import com.dat.dateca.avaliacoes.application.RegistroCobertura.Meta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Cobertura do banco e conferência de gabarito. As rotas são exclusivas de ADMIN em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
class CoberturaController {
    private final CoberturaDoBanco cobertura;

    record MetaPedido(@NotNull @Size(max = 100) String area, @NotNull Integer minimo) {}
    record Conferencia(@NotNull Boolean conferido) {}

    @GetMapping("/cobertura")
    Cobertura cobertura(@RequestParam(defaultValue = "1") long segmento) {
        return cobertura.cobertura(segmento);
    }

    @GetMapping("/cobertura/metas")
    List<Meta> metas() {
        return cobertura.metas();
    }

    @PutMapping("/cobertura/metas")
    List<Meta> metas(@RequestBody @NotNull @Size(max = 30) List<@Valid @NotNull MetaPedido> metas) {
        return cobertura.metas(metas.stream().map(m -> new Meta(m.area(), m.minimo())).toList());
    }

    @GetMapping("/prova/admin/{id}/gabarito-conferido")
    Estado conferencia(@PathVariable UUID id) {
        return cobertura.conferencia(id);
    }

    @PutMapping("/prova/admin/{id}/gabarito-conferido")
    Estado conferir(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid Conferencia pedido) {
        return cobertura.conferir(id, pedido.conferido(), conta.contaId());
    }
}
