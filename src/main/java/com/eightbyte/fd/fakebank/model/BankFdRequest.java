
package com.eightbyte.fd.fakebank.model;

import java.math.BigDecimal;

public record BankFdRequest(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        BigDecimal amount,
        Integer tenureMonths
) {
}
