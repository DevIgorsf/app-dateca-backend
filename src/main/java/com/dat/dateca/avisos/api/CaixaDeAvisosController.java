package com.dat.dateca.avisos.api;

import com.dat.dateca.avisos.application.CaixaDeAvisos;
import com.dat.dateca.avisos.application.Destinatarios;
import com.dat.dateca.avisos.domain.Notificacao;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Central de avisos de quem está logado: o aluno no aplicativo, professor, gestor e administração no painel. Os fronts
 * consultam a contagem por polling; não há WebSocket.
 */
@RestController
@RequestMapping("/notificacoes")
@RequiredArgsConstructor
class CaixaDeAvisosController {
    private final CaixaDeAvisos caixa;
    private final Destinatarios destinatarios;

    /** {@code tipo} é a categoria do aviso. */
    record NotificacaoDTO(long id, String tipo, String titulo, String mensagem, String link, Instant criadaEm,
                          boolean lida) {
        static NotificacaoDTO de(Notificacao n) {
            return new NotificacaoDTO(n.id(), n.categoria().name(), n.titulo(), n.mensagem(), n.link(), n.criadaEm(),
                    n.lida());
        }
    }

    @GetMapping
    List<NotificacaoDTO> listar(ContaAutenticada conta, @RequestParam(required = false) Integer limite) {
        return caixa.listar(destinatarios.da(conta), limite).stream().map(NotificacaoDTO::de).toList();
    }

    @GetMapping("/nao-lidas/contagem")
    Map<String, Long> contarNaoLidas(ContaAutenticada conta) {
        return Map.of("naoLidas", caixa.naoLidas(destinatarios.da(conta)));
    }

    @PostMapping("/{id}/lida")
    ResponseEntity<Void> marcarLida(ContaAutenticada conta, @PathVariable long id) {
        caixa.marcarLida(destinatarios.da(conta), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/lidas")
    ResponseEntity<Void> marcarTodasLidas(ContaAutenticada conta) {
        caixa.marcarTodasLidas(destinatarios.da(conta));
        return ResponseEntity.noContent().build();
    }
}
