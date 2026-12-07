
package com.eightbyte.fd.fakebank.service;

import com.eightbyte.fd.fakebank.model.BankFdRequest;
import com.eightbyte.fd.fakebank.model.BankFdResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class FakeBankService {

    private final Map<String, BankFdResponse> transactions =
            new ConcurrentHashMap<>();

    private final AtomicLong accountSequence =
            new AtomicLong(9000000000L);

    public BankFdResponse createFd(BankFdRequest request) {

        String transactionRef = request.transactionRef();

        // Check for duplicate transactions
        if (transactions.containsKey(transactionRef)) {
            throw new IllegalStateException("DUPLICATE_TRANSACTION");
        }

        // Simulate bank unavailability
        if (request.amount().compareTo(BigDecimal.valueOf(500)) == 0) {
            throw new IllegalStateException("BANK_UNAVAILABLE");
        }

        String maskedAccount = maskAccount(request.sourceAccount());

        BankFdResponse response;

        // Simulate insufficient funds
        if (request.amount().compareTo(BigDecimal.valueOf(13)) == 0) {

            response = new BankFdResponse(
                    transactionRef,
                    "FAILED",
                    null,
                    "INSUFFICIENT_FUNDS",
                    maskedAccount
            );

        } else {

            response = new BankFdResponse(
                    transactionRef,
                    "SUCCESS",
                    "FD" + accountSequence.incrementAndGet(),
                    null,
                    maskedAccount
            );
        }

        // Atomically store the transaction to prevent duplicates
        if (transactions.putIfAbsent(transactionRef, response) != null) {
            throw new IllegalStateException("DUPLICATE_TRANSACTION");
        }

        // Simulate a slow bank AFTER recording the transaction
        if (request.amount().compareTo(BigDecimal.valueOf(999)) == 0) {
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        return response;
    }

    public BankFdResponse getTransaction(String transactionRef) {
        return transactions.get(transactionRef);
    }

    private String maskAccount(String account) {

        return "X".repeat(account.length() - 4)
                + account.substring(account.length() - 4);
    }
}
