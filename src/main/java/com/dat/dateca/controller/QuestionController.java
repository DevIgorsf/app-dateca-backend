package com.dat.dateca.controller;

import com.dat.dateca.domain.Pagina;
import org.springframework.web.bind.annotation.RequestParam;

import com.dat.dateca.domain.question.*;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/questao")
public class QuestionController {
    @Autowired
    private QuestionService questionService;

    @Autowired
    private QuestaoBancoService questaoBancoService;

    @PostMapping
    public ResponseEntity<QuestionMultipleDTO> createQuestion(ContaAutenticada conta, @RequestBody @Valid QuestionForm questionForm) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questionService.createQuestion(questionForm, conta));
    }

    @PutMapping("/{id}")
    public ResponseEntity<QuestionMultipleDTO> updateQuestion(ContaAutenticada user, @PathVariable Long id, @RequestBody @Valid QuestionForm questionForm) {
        return ResponseEntity.status(HttpStatus.OK).body(questionService.updateQuestion(user, id, questionForm));
    }

    @GetMapping
    public Pagina<QuestionMultipleAllDTO> listar(ContaAutenticada conta, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id,asc") String sort) {
        return questionService.listar(conta, page, size, sort);
    }

    /** Banco de questões do painel, com a dificuldade calibrada pelo histórico de acertos. */
    @GetMapping("/banco")
    public QuestaoBancoService.Resultado getBanco(ContaAutenticada usuario,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "padrao,desc") String sort, @RequestParam(defaultValue = "") String busca,
            @RequestParam(defaultValue = "") String materia, @RequestParam(defaultValue = "") String dificuldade,
            @RequestParam(defaultValue = "") String origem, @RequestParam(defaultValue = "") String acervo) {
        return questaoBancoService.listar(usuario, page, size, sort, busca, materia, dificuldade, origem, acervo);
    }

    @GetMapping("/{id}")
    public ResponseEntity<QuestionMultipleDTO> getQuestion(ContaAutenticada conta, @PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.OK).body(questionService.getQuestion(conta, id));
    }

    @GetMapping("/aluno")
    public ResponseEntity<QuestionMultipleChoiceRandDTO> getQuestionAleatoria(ContaAutenticada conta) {
        return ResponseEntity.status(HttpStatus.OK).body(questionService.getQuestionAleatoria(conta));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteQuestion(ContaAutenticada user, @PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.NO_CONTENT).body(questionService.deleteQuestion(user, id));
    }

    @PostMapping("/answerQuestion/{id}")
    public ResponseEntity<QuestionAnswerDTO> answerQuestion(ContaAutenticada conta, @PathVariable String id, @RequestBody Map<String, String> requestBody) {
        String correctAnswer = requestBody.get("correctAnswer");
        return ResponseEntity.status(HttpStatus.OK).body(questionService.answerQuestion(id, correctAnswer, conta));
    }

    @GetMapping("/dados")
    public ResponseEntity<Long> getQuestionData() {
        return ResponseEntity.status(HttpStatus.OK).body(questionService.getQuestionData());
    }

    @GetMapping("/resultados")
    public ResponseEntity<QuestionResultDTO> getQuestionResult() {
        return ResponseEntity.status(HttpStatus.OK).body(questionService.getQuestionResult());
    }

    @PostMapping("/imagens")
    public ResponseEntity<QuestionMultipleChoice> salvar(
            ContaAutenticada conta,
            @RequestParam("imageFile") MultipartFile[] files,
            @RequestParam("statement") String statement,
            @RequestParam("pointsEnum") String pointsEnum,
            @RequestParam("course") Long course,
            @RequestParam("correctAnswer") Character correctAnswer,
            @RequestParam("alternativeA") String alternativeA,
            @RequestParam("alternativeB") String alternativeB,
            @RequestParam("alternativeC") String alternativeC,
            @RequestParam("alternativeD") String alternativeD,
            @RequestParam("alternativeE") String alternativeE) {
        try {


            return ResponseEntity.ok(questionService.salvarImagens(
                    conta,
                    files,
                    statement,
                    pointsEnum,
                    course,
                    correctAnswer,
                    alternativeA,
                    alternativeB,
                    alternativeC,
                    alternativeD,
                    alternativeE));
        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.badRequest().build();
        }
    }

    @PutMapping("/imagens/{id}")
    public ResponseEntity<QuestionMultipleAllDTO> updated(
            ContaAutenticada conta,
            @PathVariable Long id,
            @RequestParam("imageFile") MultipartFile[] files,
            @RequestParam("statement") String statement,
            @RequestParam("pointsEnum") String pointsEnum,
            @RequestParam("course") Long course,
            @RequestParam("correctAnswer") Character correctAnswer,
            @RequestParam("alternativeA") String alternativeA,
            @RequestParam("alternativeB") String alternativeB,
            @RequestParam("alternativeC") String alternativeC,
            @RequestParam("alternativeD") String alternativeD,
            @RequestParam("alternativeE") String alternativeE) {
        try {

            return ResponseEntity.ok(questionService.updateImagens(
                    conta,
                    id,
                    files,
                    statement,
                    pointsEnum,
                    course,
                    correctAnswer,
                    alternativeA,
                    alternativeB,
                    alternativeC,
                    alternativeD,
                    alternativeE));
        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.badRequest().build();
        }
    }
}
