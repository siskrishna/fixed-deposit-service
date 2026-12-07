package com.eightbyte.fd.deposit.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record DepositRequest(

        @NotBlank(message = "Customer reference is required")
        String customerRef,

        @NotBlank(message = "Source account is required")
        @Pattern(
                regexp = "^[0-9]{9,18}$",
                message = "Source account must contain 9 to 18 digits"
        )
        String sourceAccount,

        @NotNull(message = "Amount is required")
        @Digits(
                integer = Integer.MAX_VALUE,
                fraction = 0,
                message = "Amount must be a whole number"
        )
        BigDecimal amount,

        @NotNull(message = "Tenure is required")
        @Min(
                value = 6,
                message = "Tenure must be at least 6 months"
        )
        @Max(
                value = 60,
                message = "Tenure must not exceed 60 months"
        )
        Integer tenureMonths

) {}