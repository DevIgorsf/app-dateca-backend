package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.prova.ProvaAlunoDTO;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaResultadoDTO;
import com.dat.dateca.domain.prova.ProvaTentativaDTO;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Rotas da tentativa do aluno. As demais rotas de /prova continuam em ProvaController. */
@RestController
@RequestMapping("/prova")
@RequiredArgsConstructor
public class TentativaProvaController {
    private final TentativasProva tentativas;
    private final AlunosDaConta alunos;

    private UUID aluno(ContaAutenticada conta) {
        return alunos.alunoDaConta(conta).orElse(null);
    }

    @GetMapping("/{id}/questoes/aluno")
    public ResponseEntity<ProvaAlunoDTO> abrir(@PathVariable UUID id, ContaAutenticada conta) {
        return ResponseEntity.ok(tentativas.abrir(id, aluno(conta)));
    }

    /** Começa a contar o tempo de uma prova com duração. Idempotente. */
    @PostMapping("/{id}/iniciar")
    public ResponseEntity<ProvaAlunoDTO> iniciar(@PathVariable UUID id, ContaAutenticada conta) {
        return ResponseEntity.ok(tentativas.iniciar(id, aluno(conta)));
    }

    @PutMapping("/{id}/tentativa/respostas")
    public ResponseEntity<ProvaTentativaDTO> salvarRascunho(@PathVariable UUID id,
                                                            @RequestBody @Valid ProvaRascunhoForm form,
                                                            ContaAutenticada conta) {
        return ResponseEntity.ok(tentativas.salvarRascunho(id, form, aluno(conta)));
    }

    @GetMapping("/{id}/resultado")
    public ResponseEntity<ProvaResultadoDTO> resultado(@PathVariable UUID id, ContaAutenticada conta) {
        return ResponseEntity.ok(tentativas.resultado(id, aluno(conta)));
    }

    @PostMapping("/{id}/responder")
    public ResponseEntity<ProvaResultadoDTO> responder(@PathVariable UUID id, @RequestBody @Valid ProvaResponderForm form,
                                                       ContaAutenticada conta) {
        return ResponseEntity.ok(tentativas.responder(id, form, aluno(conta)));
    }
}
