package com.dat.dateca.infra.security;

import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.domain.user.User;
import org.springframework.web.servlet.HandlerMapping;
import org.slf4j.LoggerFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class SecurityFilter extends OncePerRequestFilter {

    @Autowired
    private TokenService tokenService;

    @Autowired
    private UserRepository repository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        var tokenJWT = recuperarToken(request);

        if (tokenJWT != null) {
            var usuario = usuarioDoToken(tokenJWT);
            if (usuario != null) {
                var authentication = new UsernamePasswordAuthenticationToken(usuario, null, usuario.getAuthorities());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        var auth = SecurityContextHolder.getContext().getAuthentication();
        User actor = auth != null && auth.getPrincipal() instanceof User user ? user : null;
        boolean completed = false;
        try {
            filterChain.doFilter(request, response);
            completed = true;
        } finally {
            int status = completed ? response.getStatus() : 500;
            if (!"GET".equals(request.getMethod()) || status >= 400) {
                Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                Object target = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
                LoggerFactory.getLogger("dateca.audit").info(
                        "actor={} role={} ip={} method={} route={} target={} status={}",
                        actor == null ? "-" : actor.getId(), actor == null ? "-" : actor.getRoles(),
                        request.getRemoteAddr(), request.getMethod(), route == null ? deniedRoute(request) : route,
                        target instanceof java.util.Map<?, ?> vars && vars.get("id") instanceof String id
                                && id.matches("[a-fA-F0-9-]{1,36}") ? id : "-", status);
            }
        }
    }

    private String deniedRoute(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI();
        String[] parts = path.split("/");
        return parts.length > 1 && parts[1].matches("[a-zA-Z-]{1,32}") ? "/" + parts[1] + "/**" : "denied";
    }

    private UserDetails usuarioDoToken(String tokenJWT) {
        com.auth0.jwt.interfaces.DecodedJWT jwt;
        try {
            jwt = tokenService.verify(tokenJWT);
        } catch (RuntimeException tokenInvalido) {
            return null;
        }
        var user = (User) repository.findByLogin(jwt.getSubject());
        return user != null && TokenService.version(user).equals(jwt.getClaim("version").asString())
                ? user : null;
    }

    private String recuperarToken(HttpServletRequest request) {
        var authorizationHeader = request.getHeader("Authorization");
        if (authorizationHeader != null) {
            return authorizationHeader.replace("Bearer ", "");
        }

        return null;
    }

}
