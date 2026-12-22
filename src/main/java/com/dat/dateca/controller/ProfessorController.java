package com.dat.dateca.controller;

import com.dat.dateca.domain.Pagina;
import org.springframework.web.bind.annotation.RequestParam;

import com.dat.dateca.domain.professor.*;
import com.dat.dateca.domain.student.StudentService;
import com.dat.dateca.domain.student.StudentWithIndex;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/professor")
public class ProfessorController {

    @Autowired
    ProfessorService professorService;

    @Autowired
    private StudentService studentService;

    @PostMapping
    @Transactional
    public ResponseEntity<ProfessorDTO> createProfessor(@RequestBody @Valid ProfessorCreate professorCreate) {
        return ResponseEntity.status(HttpStatus.CREATED).body(professorService.createProfessor(professorCreate));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProfessorDTO> getProfessor(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.OK).body(professorService.getProfessor(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProfessorDTO> updateProfessor(@PathVariable Long id, @RequestBody @Valid ProfessorUpdate professorUpdate) {
        return ResponseEntity.status(HttpStatus.OK).body(professorService.updateProfessor(id, professorUpdate));
    }

    @GetMapping
    public Pagina<ProfessorDTO> listar(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "name,asc") String sort) {
        return professorService.listar(page, size, sort);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<String> deleteProfessor(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.OK).body(professorService.deleteProfessor(id));
    }

    @GetMapping("/dados")
    public ResponseEntity<Long> getProfessorData() {
        return ResponseEntity.status(HttpStatus.OK).body(professorService.getProfessorData());
    }

    @GetMapping("/opcoes")
    public List<com.dat.dateca.domain.professor.ProfessorRepository.Opcao> opcoes() {
        return professorService.opcoes();
    }

    @PutMapping("/perfil")
    @Transactional
    public ProfessorDTO updateProfile(ContaAutenticada user,
                                      @RequestBody @Valid ProfessorUpdate data) {
        var profile = professorService.getProfile(user.contaId());
        return professorService.updateProfessor(profile.id(),
                new ProfessorUpdate(null, data.name(), data.phone(), data.email()));
    }

    @GetMapping("/perfil")
    public ResponseEntity<ProfessorDTO> getProfile(ContaAutenticada conta) {
        return ResponseEntity.status(HttpStatus.OK).body(professorService.getProfile(conta.contaId()));
    }

    @GetMapping("/ranking")
    public ResponseEntity<List<StudentWithIndex>> getRanking() {
        return ResponseEntity.status(HttpStatus.OK).body(studentService.rankingAll(null));
    }

    @PostMapping("/updatePassword")
    @Transactional
    public ResponseEntity<?> updatePassword(ContaAutenticada conta, @RequestBody @Valid String newPassword) {
        professorService.updatePassword(conta.contaId(), newPassword);
        return ResponseEntity.ok().build();
    }
}
