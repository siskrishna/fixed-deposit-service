package com.eightbyte.fd.deposit.dto;

import java.util.List;

public record ErrorResponse(

        String reasonCode,
        String message,
        String rejectType,
        String transactionRef,
        List<FieldError> errors

) {

    public record FieldError(
            String field,
            String message
    ) {}
}