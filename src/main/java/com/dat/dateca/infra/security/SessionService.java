package com.dat.dateca.infra.security;

import com.dat.dateca.comunicacao.contracts.Email;
import com.dat.dateca.comunicacao.contracts.EntregaEmail;
import com.dat.dateca.domain.user.*;
import com.dat.dateca.identidade.application.EnvioDeLinks;
import com.dat.dateca.identidade.contracts.DestinosDeRecuperacao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class SessionService implements EnvioDeLinks {
    private final SecurityTokenRepository tokens;
    private final TokenService jwt;
    private final UserRepository users;
    private final DestinosDeRecuperacao destinos;
    private final EntregaEmail mail;
    private final PasswordEncoder encoder;
    private final EntityManager em;
    private final SecureRandom random = new SecureRandom();

    @Value("${DATECA_CLIENT_URL:http://localhost:4200}")
    private String clientUrl;
    @Value("${DATECA_ADMIN_URL:http://localhost:4201}")
    private String adminUrl;

    @Override
    @Transactional
    public void enviarLink(User user, String email, boolean convite) {
        if (email == null || email.isBlank() || user.isBloqueado() || convite != user.isConvitePendente())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confira a conta e o e-mail cadastrado.");
        if (convite) user.revogar();
        String value = issue(user, "reset", Instant.now().plusSeconds(convite ? 86400 : 900));
        String base = user.getRoles() == RoleEnum.PROFESSOR ? adminUrl : clientUrl;
        try {
            mail.enviar(new Email(email, convite ? "DATECA • Primeiro acesso" : "DATECA • Recuperação de senha",
                    "Matrícula " + user.getLogin() + "\nDefina sua senha em até " + (convite ? "24 horas" : "15 minutos")
                    + " pelo link de uso único.\n" + base + "/recuperar-senha#token=" + value));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível enviar o e-mail.");
        }
    }

    private String issue(User user, String purpose, Instant expiry) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new SecurityToken(TokenService.digest(value), user.getId(), purpose,
                TokenService.version(user), expiry));
        return value;
    }

    @Transactional
    public DadosTokenJWT login(User user) {
        LoggerFactory.getLogger("dateca.audit").info("event=login actor={}", user.getId());
        return session(user, Instant.now().plusSeconds(7 * 86400));
    }

    private DadosTokenJWT session(User user, Instant expiry) {
        return new DadosTokenJWT(jwt.gerarToken(user), issue(user, "refresh", expiry));
    }

    private SecurityToken consume(String value, String purpose, HttpStatus status) {
        var token = tokens.findByDigestAndPurpose(TokenService.digest(value), purpose)
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ResponseStatusException(status, "Token inválido ou expirado."));
        tokens.delete(token);
        return token;
    }

    private User owner(SecurityToken token, HttpStatus status) {
        var user = em.find(User.class, token.getUserId(), LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.isBloqueado() || !TokenService.version(user).equals(token.getVersionHash())) {
            throw new ResponseStatusException(status, "Token inválido ou expirado.");
        }
        return user;
    }

    @Transactional
    public DadosTokenJWT refresh(String value) {
        var token = consume(value, "refresh", HttpStatus.UNAUTHORIZED);
        return session(owner(token, HttpStatus.UNAUTHORIZED), token.getExpiresAt());
    }

    @Transactional
    public void logout(String value) {
        tokens.findByDigestAndPurpose(TokenService.digest(value), "refresh").ifPresent(tokens::delete);
    }

    @Async
    public void requestReset(String login) {
        var email = destinos.emailDoAluno(login).orElse(null);
        if (email == null) return;
        var user = (User) users.findByLogin(login);
        if (user == null || user.isBloqueado() || user.getRoles() != RoleEnum.STUDENT) return;
        String value = issue(user, "reset", Instant.now().plusSeconds(900));
        try {
            mail.enviar(new Email(email, "Dateca • Recuperação de senha",
                    "Use o link em até 15 minutos para definir sua senha:\n" + clientUrl
                    + "/recuperar-senha#token=" + value + "\nSe não fez este pedido, ignore a mensagem."));
        } catch (RuntimeException e) {
            tokens.deleteById(TokenService.digest(value));
            LoggerFactory.getLogger("dateca.audit").warn("event=reset_delivery_failed actor={}", user.getId());
        }
    }

    @Transactional
    public void reset(String value, String password) {
        var user = owner(consume(value, "reset", HttpStatus.BAD_REQUEST), HttpStatus.BAD_REQUEST);
        user.setConvitePendente(false);
        user.revogar();
        user.setPassword(encoder.encode(password));
        LoggerFactory.getLogger("dateca.audit").info("event=password_reset actor={}", user.getId());
    }

    @Scheduled(fixedDelay = 3600000)
    @Transactional
    public void purge() {
        tokens.purge(Instant.now());
    }
}
