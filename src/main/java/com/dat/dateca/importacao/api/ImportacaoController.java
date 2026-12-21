package com.dat.dateca.importacao.api;

import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.application.dto.ImageContent;
import com.dat.dateca.importacao.application.dto.ImportJobStatusView;
import com.dat.dateca.importacao.application.dto.PublishResult;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UploadImportResult;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/importacao/provas")
public class ImportacaoController {

    private final ImportJobApplicationService importJobApplicationService;

    public ImportacaoController(ImportJobApplicationService importJobApplicationService) {
        this.importJobApplicationService = importJobApplicationService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadImportResult> upload(ContaAutenticada conta, @RequestParam("file") MultipartFile file) {
        UploadImportResult result = importJobApplicationService.startImport(file, conta.contaId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(result);
    }

    @GetMapping("/{jobId}")
    public ResponseEntity<ImportJobStatusView> status(ContaAutenticada conta, @PathVariable UUID jobId) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return ResponseEntity.ok(importJobApplicationService.getStatus(jobId));
    }

    @GetMapping("/{jobId}/rascunho")
    public ResponseEntity<ExamDraftReviewView> draft(ContaAutenticada conta, @PathVariable UUID jobId) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return ResponseEntity.ok(importJobApplicationService.getDraft(jobId));
    }

    @PutMapping("/{jobId}/rascunho")
    public ResponseEntity<ExamDraftReviewView> updateDraft(ContaAutenticada conta, @PathVariable UUID jobId,
                                                             @RequestBody @Valid UpdateExamDraftCommand command) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return ResponseEntity.ok(importJobApplicationService.updateDraft(jobId,
                conta.papel() == Papel.ADMIN ? command : command.semSegmento()));
    }

    @PostMapping("/{jobId}/publicar")
    public ResponseEntity<PublishResult> publish(ContaAutenticada conta, @PathVariable UUID jobId,
            @RequestBody(required = false) Publicacao opcoes) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return ResponseEntity.ok(importJobApplicationService.publish(jobId, conta.contaId(),
                opcoes != null && opcoes.paraAlunos()));
    }

    public record Publicacao(boolean paraAlunos) {
    }

    @GetMapping
    public java.util.List<ImportJobApplicationService.Summary> drafts(ContaAutenticada conta) {
        return importJobApplicationService.drafts(conta.contaId());
    }

    @PostMapping("/rascunhos")
    public ExamDraftReviewView create(ContaAutenticada conta, @RequestParam String title,
            @RequestParam(required = false) MultipartFile file) {
        return importJobApplicationService.createDraft(title, file, conta.contaId());
    }

    @GetMapping(value = "/{jobId}/original", produces = MediaType.APPLICATION_PDF_VALUE)
    public byte[] original(ContaAutenticada conta, @PathVariable UUID jobId) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return importJobApplicationService.original(jobId);
    }

    @PostMapping("/{jobId}/rascunho/questoes/{questionId}/imagens")
    public ExamDraftReviewView attach(ContaAutenticada conta, @PathVariable UUID jobId, @PathVariable UUID questionId,
                                      @RequestParam MultipartFile file,
                                      @RequestParam(required = false) Character alternativeLabel) throws java.io.IOException {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        return importJobApplicationService.attachImage(jobId, questionId, file, alternativeLabel);
    }

    @DeleteMapping("/{jobId}")
    public ResponseEntity<Void> cancel(ContaAutenticada conta, @PathVariable UUID jobId) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        importJobApplicationService.cancel(jobId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{jobId}/rascunho/imagens/{imageId}")
    public ResponseEntity<byte[]> image(ContaAutenticada conta, @PathVariable UUID jobId, @PathVariable UUID imageId) {
        importJobApplicationService.verificarAutor(jobId, conta.contaId());
        ImageContent image = importJobApplicationService.getDraftImage(jobId, imageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .body(image.content());
    }
}
