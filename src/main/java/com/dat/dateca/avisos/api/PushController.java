package com.dat.dateca.avisos.api;

import com.dat.dateca.avisos.application.AvisosNoCelular;
import com.dat.dateca.avisos.application.Destinatarios;
import com.dat.dateca.avisos.domain.AvisoInvalido;
import com.dat.dateca.avisos.domain.InscricaoPush;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/** Inscrição do aparelho do aluno no Web Push. O corpo é o de {@code PushSubscription.toJSON()} do navegador. */
@RestController
@RequestMapping("/notificacoes/push")
@RequiredArgsConstructor
class PushController {
    private final AvisosNoCelular celular;
    private final Destinatarios destinatarios;

    record Chaves(String p256dh, String auth) {}

    record Inscricao(String endpoint, Chaves keys) {}

    record Cancelamento(String endpoint) {}

    /** {@code chave} é nula quando o servidor não tem push configurado; o app então não oferece a opção. */
    @GetMapping("/chave")
    Map<String, String> chave(ContaAutenticada conta) {
        destinatarios.aluno(conta);
        var resposta = new HashMap<String, String>();
        resposta.put("chave", celular.chavePublica().orElse(null));
        return resposta;
    }

    @PostMapping("/inscricoes")
    ResponseEntity<Void> inscrever(ContaAutenticada conta, @RequestBody Inscricao pedido) {
        if (pedido == null || pedido.keys() == null) throw new AvisoInvalido("Inscrição do navegador incompleta.");
        celular.inscrever(destinatarios.aluno(conta),
                new InscricaoPush(pedido.endpoint(), pedido.keys().p256dh(), pedido.keys().auth()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/inscricoes/cancelar")
    ResponseEntity<Void> cancelar(ContaAutenticada conta, @RequestBody Cancelamento pedido) {
        celular.cancelar(destinatarios.aluno(conta), pedido == null ? null : pedido.endpoint());
        return ResponseEntity.noContent().build();
    }
}
