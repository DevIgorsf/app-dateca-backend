package com.dat.dateca.avaliacoes.api;

import com.dat.dateca.avaliacoes.contracts.PublicacaoInvalida;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.domain.simulado.SimuladoConflitoException;
import com.dat.dateca.domain.simulado.SimuladoInvalidoException;
import com.dat.dateca.exam.domain.ExamNotFoundException;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

/**
 * Traduz os erros de Avaliações para HTTP. Precede GlobalExceptions, cujo tratamento genérico de Exception
 * venceria se fosse consultado primeiro. Outros módulos ainda lançam estes erros até migrarem.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErrosAvaliacoes {

    private static ResponseEntity<StandardError> erro(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), e.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler({ProvaAccessDeniedException.class})
    ResponseEntity<StandardError> negado(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.FORBIDDEN, e, request);
    }

    @ExceptionHandler({ProvaConflitoException.class, SimuladoConflitoException.class})
    ResponseEntity<StandardError> conflito(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.CONFLICT, e, request);
    }

    @ExceptionHandler({ProvaInvalidaException.class, SimuladoInvalidoException.class, PublicacaoInvalida.class})
    ResponseEntity<StandardError> invalido(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_REQUEST, e, request);
    }

    @ExceptionHandler({ProvaNaoEncontradaException.class, ExamNotFoundException.class})
    ResponseEntity<StandardError> naoEncontrado(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.NOT_FOUND, e, request);
    }
}
