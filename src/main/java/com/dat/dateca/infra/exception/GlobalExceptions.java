package com.dat.dateca.infra.exception;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ControllerAdvice
@RestControllerAdvice
public class GlobalExceptions {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptions.class);

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<String> statusException(org.springframework.web.server.ResponseStatusException erro) {
        return ResponseEntity.status(erro.getStatusCode()).body(erro.getReason());
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<StandardError> acessoNegado(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new StandardError(LocalDateTime.now(),
                403, HttpStatus.FORBIDDEN.getReasonPhrase(), "Acesso não autorizado.", request.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleException(Exception e, HttpServletRequest request) {
        log.error("Erro não tratado em {} {}", request.getMethod(), request.getRequestURI(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Ocorreu um erro interno no servidor.");
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<StandardError> badCredentialsException(BadCredentialsException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), HttpStatus.UNAUTHORIZED.value(), HttpStatus.UNAUTHORIZED.getReasonPhrase(), "Login ou senha inválidos.", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(se);
    }

    @ExceptionHandler(InternalAuthenticationServiceException.class)
    public ResponseEntity<StandardError> internalAuthenticationServiceException(InternalAuthenticationServiceException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), HttpStatus.INTERNAL_SERVER_ERROR.value(), HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(), "Falha ao processar a autenticação.", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(se);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<StandardError> authenticationException(AuthenticationException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), HttpStatus.UNAUTHORIZED.value(), HttpStatus.UNAUTHORIZED.getReasonPhrase(), "Não autenticado.", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(se);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<StandardError> entityNotFoundHandlerMethod(EntityNotFoundException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), 404, "Not Found", e.getMessage(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(se);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<StandardError> methodArgumentNotValidException(MethodArgumentNotValidException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), 400, "Bad Request", "Verifique os campos informados.", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(se);
    }

    @ExceptionHandler(NullPointerException.class)
    public ResponseEntity<StandardError> nullPointerException(NullPointerException e, HttpServletRequest request) {
        log.error("NullPointerException em {} {}", request.getMethod(), request.getRequestURI(), e);
        StandardError se = new StandardError(LocalDateTime.now(), HttpStatus.INTERNAL_SERVER_ERROR.value(), HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(), "Ocorreu uma NullPointerException", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(se);
    }

    private static ResponseEntity<StandardError> erro(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new StandardError(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), e.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(AcessoNegadoException.class)
    public ResponseEntity<StandardError> negado(AcessoNegadoException e, HttpServletRequest request) {
        return erro(HttpStatus.FORBIDDEN, e, request);
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<StandardError> conflito(ConflitoException e, HttpServletRequest request) {
        return erro(HttpStatus.CONFLICT, e, request);
    }

    @ExceptionHandler(RequisicaoInvalidaException.class)
    public ResponseEntity<StandardError> invalida(RequisicaoInvalidaException e, HttpServletRequest request) {
        return erro(HttpStatus.BAD_REQUEST, e, request);
    }

    @ExceptionHandler(NaoEncontradoException.class)
    public ResponseEntity<StandardError> naoEncontrado(NaoEncontradoException e, HttpServletRequest request) {
        return erro(HttpStatus.NOT_FOUND, e, request);
    }

    /**
     * Estouro do limite de multipart do container: acontece antes de o arquivo chegar ao controller,
     * entao sem este handler cairia no catch-all e viraria um 500 generico.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<StandardError> maxUploadSizeExceededException(MaxUploadSizeExceededException e, HttpServletRequest request) {
        StandardError se = new StandardError(LocalDateTime.now(), HttpStatus.PAYLOAD_TOO_LARGE.value(), HttpStatus.PAYLOAD_TOO_LARGE.getReasonPhrase(), "O arquivo enviado excede o tamanho máximo permitido.", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(se);
    }
}
