package com.dat.dateca.importacao.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.importacao.application.ReusoDeQuestoes;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Copia uma questão do banco para o rascunho aberto. */
@RestController
@RequiredArgsConstructor
class ReusoDeQuestoesController {
    private final ReusoDeQuestoes reuso;

    @PostMapping("/questao/editorial/{id}/reutilizar/{job}")
    ExamDraftReviewView copiar(ContaAutenticada conta, @PathVariable String id, @PathVariable UUID job,
                               @RequestParam(required = false) UUID provaId) {
        return reuso.copiar(conta, id, job, provaId);
    }
}
