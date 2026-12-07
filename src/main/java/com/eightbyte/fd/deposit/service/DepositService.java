package com.eightbyte.fd.deposit.service;

import com.eightbyte.fd.deposit.connector.BankConnector;
import com.eightbyte.fd.deposit.dto.DepositRequest;
import com.eightbyte.fd.deposit.dto.DepositResponse;
import com.eightbyte.fd.deposit.exception.BankTimeoutException;
import com.eightbyte.fd.deposit.exception.BankUnavailableException;
import com.eightbyte.fd.deposit.util.TransactionRefGenerator;
import com.eightbyte.fd.fakebank.model.BankFdRequest;
import com.eightbyte.fd.fakebank.model.BankFdResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

import java.util.Optional;

@Service
public class DepositService {

    private final BankConnector bankConnector;
    private final TransactionRefGenerator refGenerator;

    public DepositService(
            BankConnector bankConnector,
            TransactionRefGenerator refGenerator) {

        this.bankConnector = bankConnector;
        this.refGenerator = refGenerator;
    }

    public DepositResponse createDeposit(
            String clientId,
            String idempotencyKey,
            DepositRequest request) {

        String transactionRef = refGenerator.generate(
                clientId,
                idempotencyKey
        );

        // Step 1: Check existing transaction

        Optional<BankFdResponse> existingTransaction =
                bankConnector.getTransaction(transactionRef);

        if (existingTransaction.isPresent()) {

            return mapResponse(existingTransaction.get());
        }

        // Step 2: Prepare bank request

        BankFdRequest bankRequest = new BankFdRequest(
                transactionRef,
                request.customerRef(),
                request.sourceAccount(),
                request.amount(),
                request.tenureMonths()
        );

        // Step 3: Create FD only once

        try {

            BankFdResponse bankResponse =
                    bankConnector.createFd(bankRequest);

            return mapResponse(bankResponse);

        } catch (BankTimeoutException e) {

            return pendingResponse(
                    transactionRef,
                    request
            );

        } catch (HttpClientErrorException.Conflict e) {

            try {

                return bankConnector
                        .getTransaction(transactionRef)
                        .map(this::mapResponse)
                        .orElseGet(() ->
                                pendingResponse(
                                        transactionRef,
                                        request
                                ));

            } catch (BankUnavailableException ex) {

                return pendingResponse(
                        transactionRef,
                        request
                );
            }
        }
    }

    public Optional<DepositResponse> getDeposit(
            String transactionRef) {

        return bankConnector
                .getTransaction(transactionRef)
                .map(this::mapResponse);
    }

    private DepositResponse mapResponse(
            BankFdResponse response) {

        return new DepositResponse(
                response.transactionRef(),
                response.status(),
                response.fdAccountNumber(),
                response.reason(),
                response.maskedSourceAccount()
        );
    }

    private DepositResponse pendingResponse(
            String transactionRef,
            DepositRequest request) {

        return new DepositResponse(
                transactionRef,
                "PENDING",
                null,
                null,
                maskAccount(request.sourceAccount())
        );
    }

    private String maskAccount(String account) {

        return "X".repeat(account.length() - 4)
                + account.substring(account.length() - 4);
    }
}