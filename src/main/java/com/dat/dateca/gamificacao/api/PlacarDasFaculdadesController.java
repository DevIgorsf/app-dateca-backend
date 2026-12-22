package com.dat.dateca.gamificacao.api;

import com.dat.dateca.gamificacao.application.PlacarDasFaculdades;
import com.dat.dateca.gamificacao.application.PlacarDasFaculdades.Periodo;
import com.dat.dateca.gamificacao.application.PlacarDasFaculdades.Placar;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Placar faculdade contra faculdade no aplicativo do aluno. Exclusivo de STUDENT em SecurityConfigurations. */
@RestController
@RequiredArgsConstructor
public class PlacarDasFaculdadesController {
    private final PlacarDasFaculdades placar;

    @GetMapping("/progresso/faculdades")
    public Placar placar(ContaAutenticada conta, @RequestParam(defaultValue = "SEMANA") Periodo periodo) {
        return placar.doAluno(conta, periodo);
    }
}
