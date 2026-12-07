
package com.eightbyte.fd.fakebank.model;

public record BankFdResponse(
        String transactionRef,
        String status,
        String fdAccountNumber,
        String reason,
        String maskedSourceAccount
) {
}
