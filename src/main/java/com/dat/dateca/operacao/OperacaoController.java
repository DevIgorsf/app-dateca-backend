package com.dat.dateca.operacao;

import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
@RequestMapping("/operacao")
public class OperacaoController {
    private final Operacao operacao;
    public OperacaoController(Operacao operacao) { this.operacao=operacao; }

    @PostMapping(value="/eventos", consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> receber(@Valid @RequestBody Operacao.Sinal sinal) {
        if (sinal.app()!=Operacao.App.PROFESSOR && sinal.app()!=Operacao.App.ALUNO)
            return ResponseEntity.badRequest().build();
        operacao.receber(sinal);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<Operacao.Painel> painel(@RequestParam(defaultValue="60") int minutos,
                                                  @RequestParam(required=false) Operacao.App app) {
        if (!Set.of(15,60,360,1440).contains(minutos)) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(operacao.painel(minutos,app));
    }
}
