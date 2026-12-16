package com.dat.dateca.controller;

import com.dat.dateca.domain.gamificacao.ConquistaDTO;
import com.dat.dateca.domain.gamificacao.GamificacaoService;
import com.dat.dateca.domain.gamificacao.MetaSemanalDTO;
import com.dat.dateca.domain.gamificacao.MetaSemanalForm;
import com.dat.dateca.domain.gamificacao.ProgressoDTO;
import com.dat.dateca.domain.gamificacao.RankingSemanalDTO;
import com.dat.dateca.domain.student.StudentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Progresso do aluno logado: sequência, meta, conquistas e ranking semanal com os amigos. */
@RestController
@RequestMapping("/progresso")
@RequiredArgsConstructor
public class GamificacaoController {

    private final GamificacaoService gamificacaoService;
    private final StudentService studentService;

    @GetMapping
    public ProgressoDTO progresso() {
        return gamificacaoService.progresso(studentService.getAuthenticatedStudent());
    }

    @GetMapping("/conquistas")
    public List<ConquistaDTO> conquistas() {
        return gamificacaoService.conquistas(studentService.getAuthenticatedStudent());
    }

    @PutMapping("/meta")
    public MetaSemanalDTO definirMeta(@RequestBody @Valid MetaSemanalForm form) {
        return gamificacaoService.definirMeta(form, studentService.getAuthenticatedStudent());
    }

    @GetMapping("/ranking-semanal")
    public RankingSemanalDTO rankingSemanal() {
        return gamificacaoService.rankingSemanal(studentService.getAuthenticatedStudent());
    }
}
