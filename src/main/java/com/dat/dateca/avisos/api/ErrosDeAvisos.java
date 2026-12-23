package com.dat.dateca.avisos.api;

import com.dat.dateca.avisos.domain.AvisoInvalido;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

/** Respostas de erro das rotas de avisos. A mensagem é mostrada a quem fez o pedido. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = ErrosDeAvisos.class)
class ErrosDeAvisos {
    @ExceptionHandler(AvisoInvalido.class)
    ResponseEntity<StandardError> invalido(AvisoInvalido e, HttpServletRequest request) {
        var status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), e.getMessage(), request.getRequestURI()));
    }
}
