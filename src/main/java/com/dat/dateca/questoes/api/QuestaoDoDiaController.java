package com.dat.dateca.questoes.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.application.QuestaoDoDia;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Questão do dia do aluno. A rota é exclusiva de STUDENT em SecurityConfigurations. */
@RestController
@RequestMapping("/questao/do-dia")
@RequiredArgsConstructor
public class QuestaoDoDiaController {
    private final QuestaoDoDia questaoDoDia;

    public record Escolha(String resposta) {
    }

    /** A questão de hoje e, se o aluno já respondeu, a correção. */
    @GetMapping
    public QuestaoDoDia.Dia hoje(ContaAutenticada conta) {
        return questaoDoDia.hoje(conta);
    }

    /** Uma tentativa por dia; a segunda responde 409. */
    @PostMapping("/responder")
    public QuestaoDoDia.Dia responder(ContaAutenticada conta, @RequestBody Escolha escolha) {
        return questaoDoDia.responder(conta, escolha.resposta());
    }
}
