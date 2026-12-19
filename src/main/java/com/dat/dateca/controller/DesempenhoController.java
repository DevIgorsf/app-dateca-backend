package com.dat.dateca.controller;

import com.dat.dateca.domain.desempenho.DesempenhoConsultaService;
import com.dat.dateca.domain.desempenho.EvolucaoDTO;
import com.dat.dateca.domain.desempenho.ProvaFiltroDTO;
import com.dat.dateca.domain.student.StudentService;
import com.dat.dateca.domain.user.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    private StudentService studentService;

    /** Evolução do aluno logado: o filtro de aluno vem sempre do token, nunca da requisição. */
    @GetMapping("/evolucao")
    public ResponseEntity<EvolucaoDTO> minhaEvolucao(@RequestParam(required = false) Integer semanas, @RequestParam(defaultValue="false") boolean atual) {
        return ResponseEntity.ok(consulta.evolucaoDoAluno(studentService.getAuthenticatedStudent(), semanas, atual));
    }

    /** Professores e administradores (restrito em SecurityConfigurations). */
    @GetMapping("/turma/topicos")
    public ResponseEntity<EvolucaoDTO> evolucaoDaTurma(@AuthenticationPrincipal User usuario,
                                                       @RequestParam(required = false) Integer semanas,
                                                       @RequestParam(required = false) UUID provaId,
                                                       @RequestParam(required = false) String disciplina, @RequestParam(defaultValue="false") boolean atual) {
        return ResponseEntity.ok(consulta.evolucaoDaTurma(usuario, semanas, provaId, disciplina, atual));
    }

    @GetMapping("/turma/provas")
    public ResponseEntity<List<ProvaFiltroDTO>> provasDaTurma(@AuthenticationPrincipal User usuario) {
        return ResponseEntity.ok(consulta.provasDaTurma(usuario));
    }
}
