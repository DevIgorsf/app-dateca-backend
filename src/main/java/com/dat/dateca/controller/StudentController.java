package com.dat.dateca.controller;

import com.dat.dateca.domain.Pagina;
import org.springframework.web.bind.annotation.RequestParam;

import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.professor.ProfessorDTO;
import com.dat.dateca.domain.student.*;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/aluno")
public class StudentController {

    @Autowired
    private StudentService studentService;

    @PostMapping("/cadastrar")
    @Transactional
    public ResponseEntity<StudentDTO> cadastroAluno(@RequestBody @Valid StudentRegistration cadastro) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studentService.cadastroAluno(cadastro));
    }

    @GetMapping
    public Pagina<StudentDTO> listar(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "name,asc") String sort) {
        return studentService.listar(page, size, sort);
    }

    @GetMapping("/ranking")
    public ResponseEntity<List<StudentWithIndex>> rankingStudent(ContaAutenticada conta) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studentService.rankingStudent(conta.contaId()));
    }

    @GetMapping("/ranking-geral")
    public ResponseEntity<List<StudentWithIndex>> rankingAll(ContaAutenticada conta) {
        return ResponseEntity.status(HttpStatus.OK).body(studentService.rankingAll(conta.contaId()));
    }

    /** Corpo: {@code {"aparecer": false}}. Quem sai continua vendo a própria posição. */
    @PutMapping("/ranking")
    public ResponseEntity<Void> aparecerNoRanking(ContaAutenticada conta, @RequestBody AparecerNoRanking pedido) {
        studentService.aparecerNoRanking(conta.contaId(), pedido.aparecer());
        return ResponseEntity.noContent().build();
    }

    public record AparecerNoRanking(boolean aparecer) {
    }

    @GetMapping("/perfil")
    public ResponseEntity<Student> getPerfil(ContaAutenticada conta) {
        return ResponseEntity.status(HttpStatus.OK).body(studentService.getPerfil(conta.contaId()));
    }

    @PutMapping("/perfil")
    public ResponseEntity<StudentDTO> updatePerfil(ContaAutenticada conta, @RequestBody @Valid StudentCadastro studentCadastro) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studentService.updatePerfil(conta.contaId(), studentCadastro));
    }

    @GetMapping("/dados")
    public ResponseEntity<Long> getStudentData() {
        return ResponseEntity.status(HttpStatus.OK).body(studentService.getStudentData());
    }
}
