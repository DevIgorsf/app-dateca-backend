package com.dat.dateca.gamificacao.api;

import com.dat.dateca.gamificacao.application.PlacarDasTurmas;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Placar entre as turmas da instituição na semana. Rota de GESTOR em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
public class PlacarDasTurmasController {
    private final PlacarDasTurmas placares;

    @GetMapping("/turmas/instituicao/placar")
    public PlacarDasTurmas.Placar placar(ContaAutenticada conta) {
        return placares.doGestor(conta);
    }
}
