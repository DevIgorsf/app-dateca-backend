package com.dat.dateca.importacao.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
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

/** Nova versão de uma prova importada. Aberta ao ADMIN e ao PROFESSOR autor; o serviço confere a autoria. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/prova/admin/{id}/edicao")
public class EdicaoProvaController {
    private final EdicaoProvaService edicao;

    @GetMapping
    public EdicaoProvaService.Edicao abrir(ContaAutenticada conta, @PathVariable UUID id) {
        return edicao.abrir(conta, id);
    }

    @GetMapping(value = "/original", produces = MediaType.APPLICATION_PDF_VALUE)
    public byte[] original(ContaAutenticada conta, @PathVariable UUID id) {
        return edicao.pdf(conta, id);
    }

    @GetMapping("/imagens/{imagemId}")
    public ResponseEntity<byte[]> imagem(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID imagemId) {
        var imagem = edicao.imagem(conta, id, imagemId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(imagem.contentType())).body(imagem.content());
    }

    @PostMapping("/questoes/{questaoId}/imagens")
    public ExamDraftReviewView anexar(ContaAutenticada conta, @PathVariable UUID id, @PathVariable UUID questaoId,
                                      @RequestParam MultipartFile file,
                                      @RequestParam(required = false) Character alternativeLabel) throws IOException {
        return edicao.anexar(conta, id, questaoId, file, alternativeLabel);
    }

    @PutMapping
    public ExamDraftReviewView salvar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody @Valid UpdateExamDraftCommand comando,
                                      @RequestParam(defaultValue = "false") boolean aplicar) {
        return edicao.salvar(conta, id, comando, aplicar);
    }
}
