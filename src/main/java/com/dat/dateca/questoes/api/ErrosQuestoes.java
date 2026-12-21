package com.dat.dateca.questoes.api;

import com.dat.dateca.domain.question.QuestaoAcessoNegadoException;
import com.dat.dateca.domain.question.QuestaoConflitoException;
import com.dat.dateca.domain.question.QuestaoInvalidaException;
import com.dat.dateca.infra.exception.StandardError;
import com.dat.dateca.questoes.domain.ConflitoDeSegmento;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

/** Traduz os erros de Questões para HTTP, antes do tratamento genérico de GlobalExceptions. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErrosQuestoes {

    private static ResponseEntity<StandardError> erro(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), e.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(QuestaoAcessoNegadoException.class)
    ResponseEntity<StandardError> negado(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.FORBIDDEN, e, request);
    }

    @ExceptionHandler({QuestaoConflitoException.class, ConflitoDeSegmento.class})
    ResponseEntity<StandardError> conflito(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.CONFLICT, e, request);
    }

    @ExceptionHandler(QuestaoInvalidaException.class)
    ResponseEntity<StandardError> invalido(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_REQUEST, e, request);
    }
}
