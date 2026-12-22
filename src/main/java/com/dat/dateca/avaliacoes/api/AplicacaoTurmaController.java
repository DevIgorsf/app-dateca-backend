package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Provas das turmas. O cadastro e as matrículas ficam em Acadêmico, sob o mesmo caminho. */
@RestController
@RequestMapping("/turmas")
@RequiredArgsConstructor
public class AplicacaoTurmaController {
    private final AplicacaoTurma aplicacoes;
    private final com.dat.dateca.avaliacoes.application.PlanilhaDaTurma planilhas;

    @GetMapping("/{id}")
    public AplicacaoTurma.Detalhe detalhe(ContaAutenticada conta, @PathVariable UUID id) {
        return aplicacoes.detalhe(conta, id);
    }

    @GetMapping("/minhas")
    public AplicacaoTurma.Painel minhas(ContaAutenticada conta) {
        return aplicacoes.painel(conta);
    }

    @PostMapping("/{id}/aplicacoes")
    public MontagemProvaService.Publicada publicar(ContaAutenticada conta, @PathVariable UUID id,
                                                   @Valid @RequestBody AplicacaoTurma.Publicacao pedido) {
        return aplicacoes.publicar(conta, id, pedido);
    }

    @PostMapping("/{id}/aplicacoes/{prova}/alunos/{aluno}")
    public void incluir(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID prova,
                        @PathVariable UUID aluno) {
        aplicacoes.ajustar(conta, id, prova, aluno, false);
    }

    /** Relatório da turma em CSV, para abrir na planilha. */
    @GetMapping(value = "/{id}/planilha", produces = "text/csv;charset=UTF-8")
    public org.springframework.http.ResponseEntity<String> planilha(ContaAutenticada conta, @PathVariable UUID id) {
        var arquivo = planilhas.gerar(conta, id);
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(arquivo.nome()).build().toString())
                .body(arquivo.conteudo());
    }

    @DeleteMapping("/{id}/aplicacoes/{prova}/alunos/{aluno}")
    public void dispensar(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID prova,
                          @PathVariable UUID aluno) {
        aplicacoes.ajustar(conta, id, prova, aluno, true);
    }
}
