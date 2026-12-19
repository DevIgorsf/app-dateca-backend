package com.dat.dateca.importacao.api;

import com.dat.dateca.importacao.application.EdicaoProvaService;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/prova/admin/{id}/edicao")
public class EdicaoProvaController {
    private final EdicaoProvaService edicao;

    @GetMapping
    public EdicaoProvaService.Edicao abrir(@PathVariable UUID id) {
        return edicao.abrir(id);
    }

    @GetMapping(value = "/original", produces = MediaType.APPLICATION_PDF_VALUE)
    public byte[] original(@PathVariable UUID id) {
        return edicao.pdf(id);
    }

    @GetMapping("/imagens/{imagemId}")
    public ResponseEntity<byte[]> imagem(@PathVariable UUID id, @PathVariable UUID imagemId) {
        var imagem = edicao.imagem(id, imagemId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(imagem.contentType())).body(imagem.content());
    }

    @PostMapping("/questoes/{questaoId}/imagens")
    public ExamDraftReviewView anexar(@PathVariable UUID id, @PathVariable UUID questaoId,
                                      @RequestParam MultipartFile file,
                                      @RequestParam(required = false) Character alternativeLabel) throws IOException {
        return edicao.anexar(id, questaoId, file, alternativeLabel);
    }

    @PutMapping
    public ExamDraftReviewView salvar(@PathVariable UUID id, @RequestBody @Valid UpdateExamDraftCommand comando,
                                      @RequestParam(defaultValue = "false") boolean aplicar) {
        return edicao.salvar(id, comando, aplicar);
    }
}
