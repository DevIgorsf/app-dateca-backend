package com.dat.dateca.controller;

import com.dat.dateca.domain.user.AuthenticationData;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.infra.security.DadosTokenJWT;
import com.dat.dateca.infra.security.SessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.authentication.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/login")
@RequiredArgsConstructor
public class AuthenticationController {
    private final AuthenticationManager manager;
    private final SessionService sessions;

    public record Refresh(@NotBlank @Size(max = 128) String refreshToken) {}
    public record Recovery(@NotBlank @Pattern(regexp = "[0-9]{1,18}") String login) {}
    public record Reset(@NotBlank @Size(max = 128) String token, @NotBlank @Size(min = 12, max = 72) String password) {}

    @PostMapping
    public DadosTokenJWT efetuarLogin(@RequestBody @Valid AuthenticationData dados) {
        var auth = manager.authenticate(new UsernamePasswordAuthenticationToken(dados.login(), dados.password()));
        return sessions.login((User) auth.getPrincipal());
    }

    @PostMapping("/refresh")
    public DadosTokenJWT refresh(@RequestBody @Valid Refresh data) {
        return sessions.refresh(data.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestBody @Valid Refresh data) {
        sessions.logout(data.refreshToken());
    }

    @PostMapping("/recuperar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void recuperar(@RequestBody @Valid Recovery data) {
        sessions.requestReset(data.login());
    }

    @PostMapping("/redefinir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redefinir(@RequestBody @Valid Reset data) {
        if (data.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha deve ter no máximo 72 bytes.");
        }
        sessions.reset(data.token(), data.password());
    }

    @GetMapping
    public ResponseEntity<String> teste() {
        return ResponseEntity.ok("Hello World");
    }
}
