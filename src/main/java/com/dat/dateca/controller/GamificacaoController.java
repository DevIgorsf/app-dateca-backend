package com.dat.dateca.controller;

import com.dat.dateca.domain.gamificacao.ConquistaDTO;
import com.dat.dateca.domain.gamificacao.GamificacaoService;
import com.dat.dateca.domain.gamificacao.LigaDaTurmaDTO;
import com.dat.dateca.domain.gamificacao.MetaSemanalDTO;
import com.dat.dateca.domain.gamificacao.MetaSemanalForm;
import com.dat.dateca.domain.gamificacao.ProgressoDTO;
import com.dat.dateca.domain.gamificacao.RankingDePontosDTO;
import com.dat.dateca.domain.gamificacao.RankingSemanalDTO;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Progresso do aluno logado: sequência, meta, conquistas e ranking semanal com os amigos. */
@RestController
@RequestMapping("/progresso")
@RequiredArgsConstructor
public class GamificacaoController {

    private final GamificacaoService gamificacaoService;
    private final AlunosDaConta alunos;

    @GetMapping
    public ProgressoDTO progresso(ContaAutenticada conta) {
        return gamificacaoService.progresso(alunos.idDoAluno(conta));
    }

    @GetMapping("/conquistas")
    public List<ConquistaDTO> conquistas(ContaAutenticada conta) {
        return gamificacaoService.conquistas(alunos.idDoAluno(conta));
    }

    @PutMapping("/meta")
    public MetaSemanalDTO definirMeta(ContaAutenticada conta, @RequestBody @Valid MetaSemanalForm form) {
        return gamificacaoService.definirMeta(form, alunos.idDoAluno(conta));
    }

    @GetMapping("/ranking-semanal")
    public RankingSemanalDTO rankingSemanal(ContaAutenticada conta) {
        return gamificacaoService.rankingSemanal(alunos.idDoAluno(conta));
    }

    @GetMapping("/ranking-mensal")
    public RankingDePontosDTO rankingMensal(ContaAutenticada conta) {
        return gamificacaoService.rankingDoMes(alunos.idDoAluno(conta));
    }

    /** Sem {@code turma}, a primeira turma do aluno. */
    @GetMapping("/liga")
    public LigaDaTurmaDTO liga(ContaAutenticada conta, @RequestParam(required = false) UUID turma) {
        return gamificacaoService.liga(alunos.idDoAluno(conta), turma);
    }
}
