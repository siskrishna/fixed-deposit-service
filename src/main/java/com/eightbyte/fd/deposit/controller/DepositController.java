package com.eightbyte.fd.deposit.controller;

import com.eightbyte.fd.deposit.dto.DepositRequest;
import com.eightbyte.fd.deposit.dto.DepositResponse;
import com.eightbyte.fd.deposit.dto.ErrorResponse;
import com.eightbyte.fd.deposit.exception.InvalidRequestException;
import com.eightbyte.fd.deposit.service.DepositService;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/v1/deposits")
public class DepositController {

    private final DepositService depositService;
    private final BigDecimal minimumAmount;

    public DepositController(
            DepositService depositService,
            @Value("${deposit.minimum-amount}")
            BigDecimal minimumAmount) {

        this.depositService = depositService;
        this.minimumAmount = minimumAmount;
    }

    @PostMapping
    public ResponseEntity<DepositResponse> createDeposit(

            @RequestHeader(
                    value = "Idempotency-Key",
                    required = false)
            String idempotencyKey,

            @RequestHeader(
                    value = "X-Client-Id",
                    required = false)
            String clientId,

            @Valid @RequestBody DepositRequest request,
            HttpServletRequest httpRequest) {

        List<ErrorResponse.FieldError> errors =
                new ArrayList<>();

        // Validate Idempotency-Key

        if (idempotencyKey == null
                || idempotencyKey.isBlank()) {

            errors.add(new ErrorResponse.FieldError(
                    "Idempotency-Key",
                    "Idempotency-Key is required"
            ));
        }

        // Validate Client ID

        if (clientId == null || clientId.isBlank()) {

            errors.add(new ErrorResponse.FieldError(
                    "X-Client-Id",
                    "X-Client-Id is required"
            ));
        }

        // Validate minimum deposit amount

        if (request.amount().compareTo(minimumAmount) < 0) {

            errors.add(new ErrorResponse.FieldError(
                    "amount",
                    "Amount must be at least " + minimumAmount
            ));
        }

        // Reject invalid requests

        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }

        // Process deposit request

        DepositResponse response =
                depositService.createDeposit(
                        clientId,
                        idempotencyKey,
                        request
                );

        // Pass business outcome to logging filter

        httpRequest.setAttribute(
                "depositOutcome",
                response.status()
        );

        // Return 202 if bank response is pending

        if ("PENDING".equals(response.status())) {
            return ResponseEntity.accepted().body(response);
        }

        // Return 200 for completed transactions

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{transactionRef}")
    public ResponseEntity<DepositResponse> getDeposit(
            @PathVariable String transactionRef,
            HttpServletRequest httpRequest) {

        // Retrieve existing transaction

        DepositResponse response =
                depositService.getDeposit(transactionRef)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Transaction not found"
                                ));

        // Pass business outcome to logging filter

        httpRequest.setAttribute(
                "depositOutcome",
                response.status()
        );

        return ResponseEntity.ok(response);
    }
}