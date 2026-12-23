package com.dat.dateca.acesso.api;

import com.dat.dateca.acesso.application.GestaoDeAcessos;
import com.dat.dateca.acesso.application.GestaoDeAcessos.*;
import com.dat.dateca.acesso.application.RegistroAcessos.Evento;
import com.dat.dateca.acesso.domain.Beneficio;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import com.dat.dateca.acesso.domain.Modo;
import com.dat.dateca.acesso.domain.Publico;
import com.dat.dateca.acesso.domain.Recurso;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

/**
 * Planos, liberações e diagnóstico de acesso. Só /acessos/me é aberto a alunos e professores; o restante é exclusivo
 * de ADMIN em SecurityConfigurations.
 */
@RestController
@RequestMapping("/acessos")
@RequiredArgsConstructor
public class AcessoController {
    private final GestaoDeAcessos acessos;

    public record Novo(@NotNull Publico publico, @NotBlank @Size(max = 80) String nome, @Size(max = 300) String descricao) {}
    public record BeneficioPedido(@NotNull Recurso recurso, @NotNull Modo modo, Integer limite) {}
    public record Mudanca(@NotBlank @Size(max = 80) String nome, @Size(max = 300) String descricao, @NotNull Boolean ativo, Boolean piloto, Boolean grupo,
                          @NotNull Long revisao, @NotNull @Size(max = 20) List<@Valid @NotNull BeneficioPedido> beneficios,
                          @NotNull @Size(max = 100) List<@NotNull Long> segmentos) {}
    public record LiberacaoPedido(@NotNull Long plano, @NotNull LocalDate ate, @NotBlank @Size(max = 300) String motivo) {}
    public record Revogacao(@NotBlank @Size(max = 300) String motivo) {}

    @GetMapping("/me")
    public Diagnostico meu(ContaAutenticada conta) {
        return acessos.meu(conta).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/planos")
    public List<PlanoItem> planos() {
        return acessos.planos();
    }

    @GetMapping("/planos/{id}/historico")
    public List<Evento> historico(@PathVariable long id) {
        return acessos.historicoDoPlano(id);
    }

    @PostMapping("/planos")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanoItem criar(ContaAutenticada conta, @RequestBody @Valid Novo novo) {
        return acessos.criar(novo.publico(), novo.nome(), novo.descricao(), conta.contaId());
    }

    @PutMapping("/planos/{id}")
    public PlanoItem editar(ContaAutenticada conta, @PathVariable long id, @RequestBody @Valid Mudanca m) {
        var beneficios = m.beneficios().stream().map(b -> new Beneficio(b.recurso(), b.modo(), b.limite())).toList();
        return acessos.editar(id, new Edicao(m.nome(), m.descricao(), m.ativo(), m.piloto(), m.grupo(), m.revisao(), beneficios,
                        new HashSet<>(m.segmentos())), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @DeleteMapping("/planos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(ContaAutenticada conta, @PathVariable long id) {
        if (!acessos.excluir(id, conta.contaId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping("/simulacao")
    public Simulacao simulacao() {
        return acessos.simulacao();
    }

    @GetMapping("/contas/{id}")
    public Diagnostico conta(@PathVariable long id) {
        return acessos.conta(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/contas/{id}/liberacoes")
    public Diagnostico liberar(ContaAutenticada conta, @PathVariable long id, @RequestBody @Valid LiberacaoPedido pedido) {
        return acessos.liberar(id, new Liberacao(pedido.plano(), pedido.ate(), pedido.motivo()), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/contas/{id}/liberacoes/{liberacao}/revogar")
    public Diagnostico revogar(ContaAutenticada conta, @PathVariable long id, @PathVariable long liberacao,
                               @RequestBody @Valid Revogacao pedido) {
        return acessos.revogar(id, liberacao, pedido.motivo(), conta.contaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @ExceptionHandler(ConflitoDeAcesso.class)
    ResponseEntity<StandardError> conflito(ConflitoDeAcesso e, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new StandardError(LocalDateTime.now(), 409,
                "Conflict", e.getMessage(), request.getRequestURI()));
    }
}
