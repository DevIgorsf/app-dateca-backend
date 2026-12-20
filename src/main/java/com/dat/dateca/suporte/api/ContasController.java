package com.dat.dateca.suporte.api;

import com.dat.dateca.identidade.contracts.AcaoAcesso;
import com.dat.dateca.identidade.contracts.AcessoNegado;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.TransicaoInvalida;
import com.dat.dateca.suporte.application.AtendimentoContas;
import com.dat.dateca.suporte.application.FichaConta.Conta;
import com.dat.dateca.suporte.application.FichaConta.Ficha;
import com.dat.dateca.suporte.application.FichaConta.Situacao;
import com.dat.dateca.suporte.domain.ConflitoAtendimento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Contas e suporte. A rota é exclusiva de ADMIN em SecurityConfigurations. */
@RestController
@RequestMapping("/contas")
@RequiredArgsConstructor
public class ContasController {
    private final AtendimentoContas atendimento;

    public record Pedido(@NotNull AcaoAcesso acao, @NotBlank @Size(max = 300) String motivo,
                         @NotNull @AssertTrue Boolean confirmar, @NotNull Long revisao) {}

    @GetMapping
    public List<Conta> buscar(@RequestParam(defaultValue = "") String busca,
                              @RequestParam(required = false) Papel perfil,
                              @RequestParam(required = false) Situacao situacao,
                              @RequestParam(defaultValue = "0") int pagina) {
        if (pagina < 0 || pagina > 1000000 || busca.length() > 254)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return atendimento.buscar(busca.strip(), perfil, situacao, pagina);
    }

    @GetMapping("/{id}")
    public Ficha ficha(@PathVariable long id) {
        return atendimento.ficha(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/{id}")
    public Ficha aplicar(@PathVariable long id, @AuthenticationPrincipal(expression = "id") Long autor,
                         @RequestBody @Valid Pedido pedido) {
        return atendimento.aplicar(new AtendimentoContas.Comando(id, autor, pedido.acao(), pedido.motivo(),
                pedido.revisao(), MDC.get("requestId")));
    }

    @ExceptionHandler(AcessoNegado.class)
    ResponseEntity<Void> negado() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @ExceptionHandler({TransicaoInvalida.class, ConflitoAtendimento.class})
    ResponseEntity<String> conflito(RuntimeException erro) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(erro.getMessage());
    }
}
