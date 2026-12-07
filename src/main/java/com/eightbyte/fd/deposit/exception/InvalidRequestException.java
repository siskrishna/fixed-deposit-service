package com.eightbyte.fd.deposit.exception;

import com.eightbyte.fd.deposit.dto.ErrorResponse;

import java.util.List;

public class InvalidRequestException extends RuntimeException {

    private final List<ErrorResponse.FieldError> errors;

    public InvalidRequestException(
            List<ErrorResponse.FieldError> errors) {

        super("Request validation failed");
        this.errors = List.copyOf(errors);
    }

    public List<ErrorResponse.FieldError> getErrors() {
        return errors;
    }
}