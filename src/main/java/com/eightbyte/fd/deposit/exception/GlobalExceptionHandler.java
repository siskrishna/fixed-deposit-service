package com.eightbyte.fd.deposit.exception;

import com.eightbyte.fd.deposit.dto.ErrorResponse;
import com.eightbyte.fd.deposit.util.TransactionRefGenerator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice(
        basePackages = "com.eightbyte.fd.deposit.controller"
)
public class GlobalExceptionHandler {

    private final TransactionRefGenerator refGenerator;

    public GlobalExceptionHandler(
            TransactionRefGenerator refGenerator) {

        this.refGenerator = refGenerator;
    }

    // 503 - Bank unavailable

    @ExceptionHandler(BankUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleBankUnavailable(
            BankUnavailableException ex,
            HttpServletRequest request) {

        ErrorResponse response = new ErrorResponse(
                "BANK_UNAVAILABLE",
                "Bank system is unavailable",
                "SOFT",
                resolveTransactionRef(request),
                List.of()
        );

        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(response);
    }

    // 400 - Bean validation errors

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex) {

        Map<String, String> uniqueErrors =
                new LinkedHashMap<>();

        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        uniqueErrors.putIfAbsent(
                                error.getField(),
                                error.getDefaultMessage()
                        ));

        List<ErrorResponse.FieldError> errors =
                uniqueErrors.entrySet()
                        .stream()
                        .map(entry ->
                                new ErrorResponse.FieldError(
                                        entry.getKey(),
                                        entry.getValue()
                                ))
                        .toList();

        return validationResponse(errors);
    }

    // 400 - Custom validation errors

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(
            InvalidRequestException ex) {

        return validationResponse(ex.getErrors());
    }

    // 400 - Malformed JSON

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleInvalidJson(
            HttpMessageNotReadableException ex) {

        return validationResponse(
                List.of(new ErrorResponse.FieldError(
                        "body",
                        "Invalid or malformed request body"
                ))
        );
    }

    // 404 - Transaction not found

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleStatusException(
            ResponseStatusException ex,
            HttpServletRequest request) {

        ErrorResponse response = new ErrorResponse(
                ex.getStatusCode().value() == 404
                        ? "NOT_FOUND"
                        : "REQUEST_ERROR",
                ex.getReason(),
                "HARD",
                resolveTransactionRef(request),
                List.of()
        );

        return ResponseEntity
                .status(ex.getStatusCode())
                .body(response);
    }

    private ResponseEntity<ErrorResponse> validationResponse(
            List<ErrorResponse.FieldError> errors) {

        ErrorResponse response = new ErrorResponse(
                "VALIDATION_ERROR",
                "Request validation failed",
                "HARD",
                null,
                errors
        );

        return ResponseEntity.badRequest().body(response);
    }

    private String resolveTransactionRef(
            HttpServletRequest request) {

        String clientId =
                request.getHeader("X-Client-Id");

        String idempotencyKey =
                request.getHeader("Idempotency-Key");

        if ("POST".equals(request.getMethod())
                && clientId != null
                && !clientId.isBlank()
                && idempotencyKey != null
                && !idempotencyKey.isBlank()) {

            return refGenerator.generate(
                    clientId, idempotencyKey);
        }

        if ("GET".equals(request.getMethod())) {

            String path = request.getRequestURI();

            return path.substring(
                    path.lastIndexOf("/") + 1);
        }

        return null;
    }
}