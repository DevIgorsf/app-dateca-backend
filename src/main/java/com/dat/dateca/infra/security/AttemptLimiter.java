package com.dat.dateca.infra.security;

import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Instant;
import java.util.Map;

@Component
@RequiredArgsConstructor
class AttemptLimiter implements HandlerInterceptor {
    private static final Map<String, Integer> LIMITS = Map.of(
            "/aluno/cadastrar", 5, "/login/recuperar", 5, "/login/redefinir", 10,
            "/convites/abrir", 30, "/convites/cadastro", 10);
    private final JdbcTemplate db;
    /** Só a jornada do CI aumenta: todas as telas entram pelo mesmo IP. */
    @Value("${dateca.limite.login:10}") private int limiteLogin;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod())) return true;
        String route = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        Integer limit = "/login".equals(route) ? Integer.valueOf(limiteLogin) : LIMITS.get(route);
        if (limit == null) return true;

        long now = Instant.now().getEpochSecond();
        long end = (now / 900 + 1) * 900;
        String key = route + ":" + request.getRemoteAddr() + ":" + end;
        db.update("""
                INSERT INTO security_attempt (bucket, attempts, expires_at) VALUES (?, 1, ?)
                ON DUPLICATE KEY UPDATE attempts = attempts + 1
                """, key, end);
        if (db.queryForObject("SELECT attempts FROM security_attempt WHERE bucket = ?", Integer.class, key) <= limit) {
            return true;
        }
        response.setHeader("Retry-After", Long.toString(end - now));
        response.setStatus(429);
        return false;
    }

    @Scheduled(fixedDelay = 900000)
    public void purge() {
        db.update("DELETE FROM security_attempt WHERE expires_at <= ?", Instant.now().getEpochSecond());
    }
}
