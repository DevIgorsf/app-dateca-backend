package com.dat.dateca.controller;

import java.util.UUID;
import com.dat.dateca.domain.notificacao.NotificacaoDTO;
import com.dat.dateca.domain.notificacao.NotificacaoService;
import com.dat.dateca.avisos.contracts.DestinatarioDaConta;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Notificações do aluno logado. O app consulta a contagem por polling; não há WebSocket. */
@RestController
@RequestMapping("/notificacoes")
@RequiredArgsConstructor
public class NotificacaoController {

    private final NotificacaoService notificacaoService;
    private final DestinatarioDaConta destinatarios;

    private UUID destinatario(ContaAutenticada conta) {
        return destinatarios.destinatario(conta).orElse(null);
    }

    @GetMapping
    public List<NotificacaoDTO> listar(ContaAutenticada conta, @RequestParam(required = false) Integer limite) {
        return notificacaoService.listar(destinatario(conta), limite);
    }

    @GetMapping("/nao-lidas/contagem")
    public Map<String, Long> contarNaoLidas(ContaAutenticada conta) {
        return Map.of("naoLidas", notificacaoService.contarNaoLidas(destinatario(conta)));
    }

    @PostMapping("/{id}/lida")
    public ResponseEntity<Void> marcarLida(ContaAutenticada conta, @PathVariable Long id) {
        notificacaoService.marcarLida(id, destinatario(conta));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/lidas")
    public ResponseEntity<Void> marcarTodasLidas(ContaAutenticada conta) {
        notificacaoService.marcarTodasLidas(destinatario(conta));
        return ResponseEntity.noContent().build();
    }
}
