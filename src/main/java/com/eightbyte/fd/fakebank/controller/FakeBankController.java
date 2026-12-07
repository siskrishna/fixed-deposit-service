
package com.eightbyte.fd.fakebank.controller;

import com.eightbyte.fd.fakebank.model.BankFdRequest;
import com.eightbyte.fd.fakebank.model.BankFdResponse;
import com.eightbyte.fd.fakebank.service.FakeBankService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
    @RequestMapping("/fake-bank")
public class FakeBankController {

    private final FakeBankService fakeBankService;

    public FakeBankController(FakeBankService fakeBankService) {
        this.fakeBankService = fakeBankService;
    }

    @PostMapping("/fd")
    public ResponseEntity<?> createFd(
            @RequestBody BankFdRequest request) {

        try {

            BankFdResponse response =
                    fakeBankService.createFd(request);

            return ResponseEntity.ok(response);

        } catch (IllegalStateException e) {

            if ("DUPLICATE_TRANSACTION".equals(e.getMessage())) {

                return ResponseEntity
                        .status(HttpStatus.CONFLICT)
                        .body(Map.of(
                                "code", "DUPLICATE_TRANSACTION"
                        ));
            }

            if ("BANK_UNAVAILABLE".equals(e.getMessage())) {

                return ResponseEntity
                        .status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(Map.of(
                                "code", "BANK_UNAVAILABLE"
                        ));
            }

            throw e;
        }
    }

    @GetMapping("/transactions/{transactionRef}")
    public ResponseEntity<?> getTransaction(
            @PathVariable String transactionRef) {

        BankFdResponse response =
                fakeBankService.getTransaction(transactionRef);

        if (response == null) {

            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(Map.of("code", "NOT_FOUND"));
        }

        return ResponseEntity.ok(response);
    }
}
