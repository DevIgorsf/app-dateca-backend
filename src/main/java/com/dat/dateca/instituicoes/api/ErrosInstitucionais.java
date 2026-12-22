package com.dat.dateca.instituicoes.api;

import com.dat.dateca.infra.exception.StandardError;
import com.dat.dateca.instituicoes.domain.ConflitoInstitucional;
import com.dat.dateca.instituicoes.domain.EnvioIndisponivel;
import com.dat.dateca.instituicoes.domain.ForaDaGestao;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

/** Respostas de erro das rotas de instituições, gestão e convites. A mensagem é mostrada a quem fez o pedido. */
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = ErrosInstitucionais.class)
class ErrosInstitucionais {
    @ExceptionHandler(ConflitoInstitucional.class)
    ResponseEntity<StandardError> conflito(ConflitoInstitucional e, HttpServletRequest request) {
        return erro(HttpStatus.CONFLICT, e.getMessage(), request);
    }

    @ExceptionHandler(ForaDaGestao.class)
    ResponseEntity<StandardError> foraDaGestao(ForaDaGestao e, HttpServletRequest request) {
        return erro(HttpStatus.FORBIDDEN, e.getMessage(), request);
    }

    @ExceptionHandler(EnvioIndisponivel.class)
    ResponseEntity<StandardError> envio(EnvioIndisponivel e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_GATEWAY, e.getMessage(), request);
    }

    private static ResponseEntity<StandardError> erro(HttpStatus status, String mensagem, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), mensagem, request.getRequestURI()));
    }
}
