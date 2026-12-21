package com.dat.dateca.controller;

import com.dat.dateca.domain.desempenho.DesempenhoConsultaService;
import com.dat.dateca.domain.desempenho.EvolucaoDTO;
import com.dat.dateca.domain.desempenho.ProvaFiltroDTO;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/desempenho")
public class DesempenhoController {

    @Autowired
    private DesempenhoConsultaService consulta;

    @Autowired
    private AlunosDaConta alunos;

    /** Evolução do aluno logado: o filtro de aluno vem sempre do token, nunca da requisição. */
    @GetMapping("/evolucao")
    public ResponseEntity<EvolucaoDTO> minhaEvolucao(ContaAutenticada conta, @RequestParam(required = false) Integer semanas, @RequestParam(defaultValue="false") boolean atual) {
        return ResponseEntity.ok(consulta.evolucaoDoAluno(alunos.idDoAluno(conta), semanas, atual));
    }

    /** Professores e administradores (restrito em SecurityConfigurations). */
    @GetMapping("/turma/topicos")
    public ResponseEntity<EvolucaoDTO> evolucaoDaTurma(ContaAutenticada usuario,
                                                       @RequestParam(required = false) Integer semanas,
                                                       @RequestParam(required = false) UUID provaId,
                                                       @RequestParam(required = false) String disciplina, @RequestParam(defaultValue="false") boolean atual) {
        return ResponseEntity.ok(consulta.evolucaoDaTurma(usuario, semanas, provaId, disciplina, atual));
    }

    @GetMapping("/turma/provas")
    public ResponseEntity<List<ProvaFiltroDTO>> provasDaTurma(ContaAutenticada usuario) {
        return ResponseEntity.ok(consulta.provasDaTurma(usuario));
    }
}
