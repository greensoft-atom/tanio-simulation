package io.tanio.common.error;

import java.util.Arrays;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception of a controller into an {@link ErrorResponse}. */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> refused(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(ErrorResponse.of(e.getCode(), e.getMessage()));
    }

    /** The phone hung up before it got the whole answer. That's normal, and nobody is there for an error message. */
    @ExceptionHandler(ClientAbortException.class)
    void clientIsGone(ClientAbortException e, HttpServletResponse response) {
        log.debug("The client hung up: {}", e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) throws Exception {
        if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
            throw e; // Spring Security answers these, see ApiSecurityConfig
        }
        log.error("Unexpected error", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of("INTERNAL_ERROR", "Something went wrong on the server"));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatus status, WebRequest request) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(status).body(ErrorResponse.of("VALIDATION_FAILED", message));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatus status, WebRequest request) {
        return ResponseEntity.status(status).body(ErrorResponse.of("BAD_REQUEST", "The request body isn't valid JSON, or a field has the wrong type"));
    }

    /** A wrong value in the parameters of the URL that belong together, for example ?limit=abc. */
    @Override
    protected ResponseEntity<Object> handleBindException(BindException e, HttpHeaders headers, HttpStatus status, WebRequest request) {
        String message = e.getFieldErrors().stream()
                .map(f -> f.getField() + ": wrong value")
                .sorted()
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(status).body(ErrorResponse.of("VALIDATION_FAILED", message));
    }

    /** A wrong value in the path or in one parameter of the URL, for example ?status=NONSENSE. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e, HttpHeaders headers, HttpStatus status, WebRequest request) {
        String name = e instanceof MethodArgumentTypeMismatchException ? ((MethodArgumentTypeMismatchException) e).getName() : e.getPropertyName();
        Class<?> type = e.getRequiredType();
        String allowed = type != null && type.isEnum() ? "one of " + Arrays.toString(type.getEnumConstants()) : "wrong value";
        return ResponseEntity.status(status).body(ErrorResponse.of("VALIDATION_FAILED", name + ": " + allowed));
    }

    /** For example the header Idempotency-Key is missing. The message names it. */
    @Override
    protected ResponseEntity<Object> handleServletRequestBindingException(
            ServletRequestBindingException e, HttpHeaders headers, HttpStatus status, WebRequest request) {
        return ResponseEntity.status(status).body(ErrorResponse.of("VALIDATION_FAILED", e.getMessage()));
    }

    /** All other errors that Spring MVC finds itself, for example a wrong HTTP method. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatus status, WebRequest request) {
        return new ResponseEntity<>(ErrorResponse.of(status.name(), status.getReasonPhrase()), headers, status);
    }
}
