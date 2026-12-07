
package com.eightbyte.fd.deposit.dto;

public record DepositResponse(

        String transactionRef,
        String status,
        String fdAccountNumber,
        String reasonCode,
        String maskedSourceAccount

) {
}
