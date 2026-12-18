package com.selassies.table.web;

import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.PartyTooLargeException;
import com.selassies.table.exception.SlotTakenException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String INVALID_REQUEST = "Invalid request";
    private static final String INVALID_VALUE = "has an invalid value";

    public record ApiError(Instant timestamp, int status, String error, String message, Map<String, String> fields) {}

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> notFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(f -> fields.put(f.getField(), describe(f)));
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, fields);
    }

    @ExceptionHandler(SlotTakenException.class)
    public ResponseEntity<ApiError> slotTaken(SlotTakenException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ResponseEntity<ApiError> idempotencyKeyReused(IdempotencyKeyReusedException ex) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(PartyTooLargeException.class)
    public ResponseEntity<ApiError> partyTooLarge(PartyTooLargeException ex) {
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, Map.of("partySize", ex.getMessage()));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> missingHeader(MissingRequestHeaderException ex) {
        Map<String, String> fields = Map.of(ex.getHeaderName(), "is required");
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, fields);
    }

    // Raised instead of MethodArgumentNotValidException when a controller method also has
    // constraints on a plain parameter, such as the Idempotency-Key header. It can carry
    // errors for the body and for those parameters together.
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> invalidParameter(HandlerMethodValidationException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBeanResults().forEach(body -> body.getFieldErrors()
                .forEach(f -> fields.put(f.getField(), describe(f))));
        ex.getValueResults().forEach(result -> fields.put(
                nameOf(result.getMethodParameter()),
                result.getResolvableErrors().getFirst().getDefaultMessage()));
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, fields);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(HttpStatus.BAD_REQUEST, INVALID_REQUEST, Map.of(ex.getName(), INVALID_VALUE));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableBody(HttpMessageNotReadableException ex) {
        String message = "Request body is missing or is not valid JSON";
        return build(HttpStatus.BAD_REQUEST, message, Map.of());
    }

    // A value that could not be converted (for example time=abc) carries Spring's internal
    // conversion message, which names Java classes. Clients get a plain message instead.
    private static String describe(FieldError error) {
        return error.isBindingFailure() ? INVALID_VALUE : error.getDefaultMessage();
    }

    private static String nameOf(MethodParameter parameter) {
        RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
        return header != null ? header.value() : parameter.getParameterName();
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, Map<String, String> fields) {
        return ResponseEntity.status(status)
                .body(new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, fields));
    }
}
