package com.dat.dateca.avisos.api;

import com.dat.dateca.avisos.application.Destinatarios;
import com.dat.dateca.avisos.application.PreferenciasDeAvisos;
import com.dat.dateca.avisos.domain.AvisoInvalido;
import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Preferencias;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Que avisos a pessoa quer receber, na central e no celular. */
@RestController
@RequestMapping("/notificacoes/preferencias")
@RequiredArgsConstructor
class PreferenciasController {
    private final PreferenciasDeAvisos preferencias;
    private final Destinatarios destinatarios;

    record ItemDTO(String categoria, String rotulo, boolean ligada, boolean opcional, boolean celular) {}

    record Pedido(@NotNull Boolean ligada) {}

    @GetMapping
    List<ItemDTO> listar(ContaAutenticada conta) {
        return itens(preferencias.de(destinatarios.da(conta)));
    }

    @PutMapping("/{categoria}")
    List<ItemDTO> alterar(ContaAutenticada conta, @PathVariable String categoria, @RequestBody @Validated Pedido pedido) {
        return itens(preferencias.alterar(destinatarios.da(conta), categoria(categoria), pedido.ligada()));
    }

    private static Categoria categoria(String nome) {
        try {
            return Categoria.valueOf(nome);
        } catch (IllegalArgumentException desconhecida) {
            throw new AvisoInvalido("Tipo de aviso desconhecido.");
        }
    }

    private static List<ItemDTO> itens(Preferencias p) {
        return p.itens().stream().map(i -> new ItemDTO(i.categoria().name(), i.categoria().rotulo(), i.ligada(),
                i.categoria().opcional(), i.categoria().push())).toList();
    }
}
