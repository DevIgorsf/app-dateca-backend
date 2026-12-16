package com.dat.dateca.controller;

import com.dat.dateca.domain.notificacao.NotificacaoDTO;
import com.dat.dateca.domain.notificacao.NotificacaoService;
import com.dat.dateca.domain.student.StudentService;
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
    private final StudentService studentService;

    @GetMapping
    public List<NotificacaoDTO> listar(@RequestParam(required = false) Integer limite) {
        return notificacaoService.listar(studentService.getAuthenticatedStudent(), limite);
    }

    @GetMapping("/nao-lidas/contagem")
    public Map<String, Long> contarNaoLidas() {
        return Map.of("naoLidas", notificacaoService.contarNaoLidas(studentService.getAuthenticatedStudent()));
    }

    @PostMapping("/{id}/lida")
    public ResponseEntity<Void> marcarLida(@PathVariable Long id) {
        notificacaoService.marcarLida(id, studentService.getAuthenticatedStudent());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/lidas")
    public ResponseEntity<Void> marcarTodasLidas() {
        notificacaoService.marcarTodasLidas(studentService.getAuthenticatedStudent());
        return ResponseEntity.noContent().build();
    }
}
