package com.dat.dateca.controller;

import com.dat.dateca.domain.caderno.CadernoDTO;
import com.dat.dateca.domain.caderno.CadernoResumoDTO;
import com.dat.dateca.domain.caderno.CadernoService;
import com.dat.dateca.domain.caderno.RevisaoForm;
import com.dat.dateca.domain.caderno.RevisaoResultadoDTO;
import com.dat.dateca.domain.caderno.RevisoesHojeDTO;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Caderno de erros do aluno logado. Item de outro aluno responde 404. */
@RestController
@RequestMapping("/caderno")
@RequiredArgsConstructor
public class CadernoController {

    private final CadernoService cadernoService;
    private final AlunosDaConta alunos;

    @GetMapping
    public CadernoDTO listar(ContaAutenticada conta, @RequestParam(required = false) String topico) {
        return cadernoService.listar(alunos.idDoAluno(conta), topico);
    }

    /** Leve, para o contador do painel. */
    @GetMapping("/resumo")
    public CadernoResumoDTO resumo(ContaAutenticada conta) {
        return cadernoService.resumo(alunos.idDoAluno(conta));
    }

    @GetMapping("/revisoes")
    public RevisoesHojeDTO revisoesDeHoje(ContaAutenticada conta) {
        return cadernoService.revisoesDeHoje(alunos.idDoAluno(conta));
    }

    @PostMapping("/{itemId}/revisao")
    public RevisaoResultadoDTO revisar(ContaAutenticada conta, @PathVariable UUID itemId, @RequestBody @Valid RevisaoForm form) {
        return cadernoService.revisar(itemId, form, alunos.idDoAluno(conta));
    }
}
