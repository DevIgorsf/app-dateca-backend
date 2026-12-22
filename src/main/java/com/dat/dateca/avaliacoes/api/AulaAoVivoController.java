package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.application.AulaAoVivo;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Aula ao vivo. O professor conduz pela turma, em {@code /turmas/{id}/ao-vivo}, rota de ADMIN e PROFESSOR. O aluno
 * acompanha e responde em {@code /ao-vivo}, rota de STUDENT. Sem aula, as consultas respondem 204.
 */
@RestController
@RequiredArgsConstructor
public class AulaAoVivoController {
    private final AulaAoVivo aulas;

    public record Inicio(UUID prova) {
    }

    public record Escolha(UUID questao, Character alternativa) {
    }

    @GetMapping("/turmas/{id}/ao-vivo")
    public ResponseEntity<AulaAoVivo.Painel> atual(ContaAutenticada conta, @PathVariable UUID id) {
        return aulas.atual(conta, id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/turmas/{id}/ao-vivo")
    public AulaAoVivo.Painel iniciar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody Inicio inicio) {
        return aulas.iniciar(conta, id, inicio.prova());
    }

    @PostMapping("/turmas/{id}/ao-vivo/revelar")
    public AulaAoVivo.Painel revelar(ContaAutenticada conta, @PathVariable UUID id, @RequestBody AulaAoVivo.Avanco avanco) {
        return aulas.revelar(conta, id, avanco);
    }

    @PostMapping("/turmas/{id}/ao-vivo/proxima")
    public AulaAoVivo.Painel proxima(ContaAutenticada conta, @PathVariable UUID id, @RequestBody AulaAoVivo.Avanco avanco) {
        return aulas.proxima(conta, id, avanco);
    }

    @PostMapping("/turmas/{id}/ao-vivo/encerrar")
    public AulaAoVivo.Painel encerrar(ContaAutenticada conta, @PathVariable UUID id) {
        return aulas.encerrar(conta, id);
    }

    @GetMapping("/ao-vivo")
    public ResponseEntity<AulaAoVivo.ParaAluno> doAluno(ContaAutenticada conta) {
        return aulas.doAluno(conta).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/ao-vivo/{id}/responder")
    public AulaAoVivo.ParaAluno responder(ContaAutenticada conta, @PathVariable UUID id, @RequestBody Escolha escolha) {
        return aulas.responder(conta, id, escolha.questao(), escolha.alternativa());
    }
}
