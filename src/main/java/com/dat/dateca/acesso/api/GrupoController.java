package com.dat.dateca.acesso.api;

import com.dat.dateca.acesso.application.GruposDoPlano;
import com.dat.dateca.acesso.application.GruposDoPlano.Convite;
import com.dat.dateca.acesso.application.GruposDoPlano.VisaoDoGrupo;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

/**
 * Plano em grupo. As rotas de /acessos/me/grupo são do aluno; a ficha do grupo de uma conta é de ADMIN, como o
 * restante de /acessos, em SecurityConfigurations.
 */
@RestController
@RequestMapping("/acessos")
@RequiredArgsConstructor
public class GrupoController {
    private final GruposDoPlano grupos;

    public record Entrada(@NotBlank @Size(max = 20) String codigo) {}

    /** Sem grupo, responde 204. */
    @GetMapping("/me/grupo")
    public ResponseEntity<VisaoDoGrupo> meu(ContaAutenticada conta) {
        return grupos.meu(conta.contaId()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/me/grupo/convites/{codigo}")
    public Convite convite(@PathVariable String codigo) {
        return grupos.convite(codigo).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/me/grupo/entrar")
    public VisaoDoGrupo entrar(ContaAutenticada conta, @RequestBody @Valid Entrada entrada) {
        return grupos.entrar(conta.contaId(), entrada.codigo());
    }

    @PostMapping("/me/grupo/sair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sair(ContaAutenticada conta) {
        grupos.sair(conta.contaId());
    }

    @DeleteMapping("/me/grupo/membros/{membro}")
    public VisaoDoGrupo remover(ContaAutenticada conta, @PathVariable long membro) {
        return grupos.remover(conta.contaId(), membro);
    }

    @PostMapping("/me/grupo/codigo")
    public VisaoDoGrupo novoCodigo(ContaAutenticada conta) {
        return grupos.novoCodigo(conta.contaId());
    }

    /** Sem grupo, responde 204. */
    @GetMapping("/contas/{id}/grupo")
    public ResponseEntity<VisaoDoGrupo> daConta(@PathVariable long id) {
        return grupos.daConta(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @ExceptionHandler(ConflitoDeAcesso.class)
    ResponseEntity<StandardError> conflito(ConflitoDeAcesso e, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new StandardError(LocalDateTime.now(), 409,
                "Conflict", e.getMessage(), request.getRequestURI()));
    }
}
