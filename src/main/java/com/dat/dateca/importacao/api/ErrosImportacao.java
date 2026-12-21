package com.dat.dateca.importacao.api;

import com.dat.dateca.importacao.domain.exceptions.CorruptedPdfException;
import com.dat.dateca.importacao.domain.exceptions.ExtractionFailedException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobNotFoundException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException;
import com.dat.dateca.importacao.domain.exceptions.UnsupportedFileTypeException;
import com.dat.dateca.infra.exception.StandardError;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

/** Traduz os erros de Importação para HTTP, antes do tratamento genérico de GlobalExceptions. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErrosImportacao {

    private static ResponseEntity<StandardError> erro(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), e.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ImportJobNotFoundException.class)
    ResponseEntity<StandardError> naoEncontrado(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.NOT_FOUND, e, request);
    }

    @ExceptionHandler({UnsupportedFileTypeException.class, CorruptedPdfException.class})
    ResponseEntity<StandardError> arquivoInvalido(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_REQUEST, e, request);
    }

    @ExceptionHandler(ImportJobStateConflictException.class)
    ResponseEntity<StandardError> conflito(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.CONFLICT, e, request);
    }

    @ExceptionHandler(ExtractionFailedException.class)
    ResponseEntity<StandardError> extracaoFalhou(RuntimeException e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_GATEWAY, e, request);
    }
}
