package com.dat.dateca.gamificacao.api;

import com.dat.dateca.gamificacao.application.MetaDaTurma;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Meta coletiva da turma. O professor consulta e define em {@code /turmas/{id}/meta}, rota de ADMIN e PROFESSOR; o
 * aluno acompanha em {@code /progresso/liga/meta}, junto da liga da turma.
 */
@RestController
@RequiredArgsConstructor
public class MetaDaTurmaController {
    private final MetaDaTurma metas;

    public record Definicao(Integer questoes) {
    }

    @GetMapping("/turmas/{id}/meta")
    public MetaDaTurma.Meta doDocente(ContaAutenticada conta, @PathVariable UUID id) {
        return metas.doDocente(conta, id);
    }

    @PutMapping("/turmas/{id}/meta")
    public MetaDaTurma.Meta definir(ContaAutenticada conta, @PathVariable UUID id, @RequestBody Definicao definicao) {
        return metas.definir(conta, id, definicao.questoes());
    }

    @GetMapping("/progresso/liga/meta")
    public MetaDaTurma.Meta doAluno(ContaAutenticada conta, @RequestParam UUID turma) {
        return metas.doAluno(conta, turma);
    }
}
