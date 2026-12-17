package com.dat.dateca.exam.api;

import com.dat.dateca.exam.application.ExamQueryService;
import com.dat.dateca.exam.application.dto.ExamDetailView;
import com.dat.dateca.exam.application.dto.ExamSummaryView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/exames")
public class ExamController {

    private final ExamQueryService examQueryService;

    private final com.dat.dateca.importacao.application.EdicaoProvaService edicao;

    public ExamController(ExamQueryService examQueryService,
                          com.dat.dateca.importacao.application.EdicaoProvaService edicao) {
        this.edicao = edicao;
        this.examQueryService = examQueryService;
    }

    @org.springframework.web.bind.annotation.PostMapping("/{id}/atividade")
    public java.util.Map<String, UUID> disponibilizar(@PathVariable UUID id) {
        return java.util.Map.of("provaId", edicao.disponibilizar(id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExamDetailView> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(examQueryService.getById(id));
    }

    @GetMapping
    public ResponseEntity<Page<ExamSummaryView>> list(Pageable pageable) {
        return ResponseEntity.ok(examQueryService.list(pageable));
    }
}
