
package com.eightbyte.fd;

import com.eightbyte.fd.deposit.connector.BankConnector;
import com.eightbyte.fd.fakebank.service.FakeBankService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=18080",
                "bank.base-url=http://localhost:18080/fake-bank"
        }
)
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(
        classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD
)
class DepositIntegrationTest {

    private static final String SOURCE_ACCOUNT = "501234567890";

    private RestClient restClient;

    @MockitoSpyBean
    private BankConnector bankConnector;

    @MockitoSpyBean
    private FakeBankService fakeBankService;

    @BeforeEach
    void setUp() {

        restClient = RestClient.builder()
                .baseUrl("http://localhost:18080")
                .defaultStatusHandler(
                        status -> status.isError(),
                        (request, response) -> {}
                )
                .build();

        clearInvocations(bankConnector, fakeBankService);
    }

    private String generateKey() {
        return UUID.randomUUID().toString();
    }

    private Map<String, Object> requestBody(
            int amount,
            int tenureMonths) {

        return Map.of(
                "customerRef", "CUST-1001",
                "sourceAccount", SOURCE_ACCOUNT,
                "amount", amount,
                "tenureMonths", tenureMonths
        );
    }

    private ResponseEntity<Map> createDeposit(
            String key,
            int amount,
            int tenureMonths) {

        RestClient.RequestBodySpec request =
                restClient.post()
                        .uri("/v1/deposits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Client-Id", "novio");

        if (key != null) {
            request.header("Idempotency-Key", key);
        }

        return request
                .body(requestBody(amount, tenureMonths))
                .retrieve()
                .toEntity(Map.class);
    }

    private Map responseBody(ResponseEntity<Map> response) {

        assertNotNull(response.getBody());

        return response.getBody();
    }

    // TEST 1: Normal FD creation

    @Test
    void shouldCreateDepositSuccessfully() {

        ResponseEntity<Map> response =
                createDeposit(generateKey(), 25000, 12);

        assertEquals(200, response.getStatusCode().value());

        Map body = responseBody(response);

        assertEquals("SUCCESS", body.get("status"));

        assertNotNull(body.get("fdAccountNumber"));

        assertEquals(
                "XXXXXXXX7890",
                body.get("maskedSourceAccount")
        );

        assertNotNull(body.get("transactionRef"));

        assertTrue(
                body.get("transactionRef")
                        .toString()
                        .matches("FD[0-9a-fA-F]{18}")
        );

        verify(bankConnector, times(1))
                .createFd(any());
    }

    // TEST 2: Duplicate request with same key

    @Test
    void shouldReturnSameDepositForSameKey() {

        String key = generateKey();

        ResponseEntity<Map> first =
                createDeposit(key, 25000, 12);

        ResponseEntity<Map> second =
                createDeposit(key, 25000, 12);

        assertEquals(200, first.getStatusCode().value());

        assertEquals(200, second.getStatusCode().value());

        assertEquals(
                responseBody(first),
                responseBody(second)
        );

        assertEquals(
                "SUCCESS",
                responseBody(second).get("status")
        );

        verify(bankConnector, times(1))
                .createFd(any());
    }

    // TEST 3: Insufficient funds and safe retry

    @Test
    void shouldReturnInsufficientFunds() {

        String key = generateKey();

        ResponseEntity<Map> first =
                createDeposit(key, 13, 12);

        ResponseEntity<Map> second =
                createDeposit(key, 13, 12);

        assertEquals(200, first.getStatusCode().value());

        assertEquals(200, second.getStatusCode().value());

        assertEquals(
                "FAILED",
                responseBody(first).get("status")
        );

        assertEquals(
                "INSUFFICIENT_FUNDS",
                responseBody(first).get("reasonCode")
        );

        assertEquals(
                responseBody(first),
                responseBody(second)
        );

        verify(bankConnector, times(1))
                .createFd(any());
    }

    // TEST 4: Slow bank returns PENDING

    @Test
    void shouldReturnPendingOnTimeout() {

        ResponseEntity<Map> response =
                createDeposit(generateKey(), 999, 12);

        assertEquals(202, response.getStatusCode().value());

        Map body = responseBody(response);

        assertEquals("PENDING", body.get("status"));

        assertNotNull(body.get("transactionRef"));

        verify(bankConnector, times(1))
                .createFd(any());
    }

    // TEST 5: Safe retry after timeout

    @Test
    void shouldRecoverDepositAfterTimeout() {

        String key = generateKey();

        ResponseEntity<Map> first =
                createDeposit(key, 999, 12);

        assertEquals(202, first.getStatusCode().value());

        assertEquals(
                "PENDING",
                responseBody(first).get("status")
        );

        ResponseEntity<Map> second =
                createDeposit(key, 999, 12);

        assertEquals(200, second.getStatusCode().value());

        assertEquals(
                "SUCCESS",
                responseBody(second).get("status")
        );

        assertNotNull(
                responseBody(second).get("fdAccountNumber")
        );

        assertEquals(
                responseBody(first).get("transactionRef"),
                responseBody(second).get("transactionRef")
        );

        verify(bankConnector, times(1))
                .createFd(any());

        verify(bankConnector, times(2))
                .getTransaction(anyString());
    }

    // TEST 6: Bank unavailable

    @Test
    void shouldReturnBankUnavailable() {

        ResponseEntity<Map> response =
                createDeposit(generateKey(), 500, 12);

        assertEquals(503, response.getStatusCode().value());

        Map body = responseBody(response);

        assertEquals(
                "BANK_UNAVAILABLE",
                body.get("reasonCode")
        );

        assertEquals("SOFT", body.get("rejectType"));
    }

    // TEST 7: Circuit breaker after five failures

    @Test
    void shouldOpenCircuitBreakerAfterFiveFailures() {

        for (int i = 0; i < 5; i++) {

            ResponseEntity<Map> response =
                    createDeposit(generateKey(), 500, 12);

            assertEquals(
                    503,
                    response.getStatusCode().value()
            );
        }

        verify(bankConnector, times(5))
                .createFd(any());

        // Clear previous bank invocation history

        clearInvocations(fakeBankService);

        // Valid request must now be blocked

        ResponseEntity<Map> blocked =
                createDeposit(generateKey(), 25000, 12);

        assertEquals(
                503,
                blocked.getStatusCode().value()
        );

        assertEquals(
                "BANK_UNAVAILABLE",
                responseBody(blocked).get("reasonCode")
        );

        assertEquals(
                "SOFT",
                responseBody(blocked).get("rejectType")
        );

        // Verify no request reached the bank service

        verifyNoInteractions(fakeBankService);
    }

    // TEST 8: Invalid tenure

    @Test
    void shouldRejectInvalidTenure() {

        ResponseEntity<Map> response =
                createDeposit(generateKey(), 25000, 3);

        assertEquals(400, response.getStatusCode().value());

        Map body = responseBody(response);

        assertEquals("HARD", body.get("rejectType"));

        assertEquals(
                "VALIDATION_ERROR",
                body.get("reasonCode")
        );

        assertTrue(
                body.get("errors")
                        .toString()
                        .contains("tenureMonths")
        );

        verifyNoInteractions(bankConnector);
    }

    // TEST 9: Missing Idempotency-Key

    @Test
    void shouldRejectMissingIdempotencyKey() {

        ResponseEntity<Map> response =
                createDeposit(null, 25000, 12);

        assertEquals(400, response.getStatusCode().value());

        Map body = responseBody(response);

        assertEquals("HARD", body.get("rejectType"));

        assertTrue(
                body.get("errors")
                        .toString()
                        .contains("Idempotency-Key")
        );

        verifyNoInteractions(bankConnector);
    }

    // TEST 10: Unknown transaction reference

    @Test
    void shouldReturnNotFoundForUnknownTransaction() {

        ResponseEntity<Map> response =
                restClient.get()
                        .uri("/v1/deposits/FD000000000000000000")
                        .retrieve()
                        .toEntity(Map.class);

        assertEquals(404, response.getStatusCode().value());
    }

    // TEST 11: Secure logging

    @Test
    void shouldNotLogFullAccountNumber(
            CapturedOutput output) {

        ResponseEntity<Map> response =
                createDeposit(generateKey(), 25000, 12);

        assertEquals(200, response.getStatusCode().value());

        assertEquals(
                "XXXXXXXX7890",
                responseBody(response).get("maskedSourceAccount")
        );

        String logs = output.getAll();

        assertTrue(logs.contains("transactionRef="));

        assertTrue(logs.contains("outcome=SUCCESS"));

        assertTrue(logs.contains("durationMs="));

        assertFalse(
                logs.contains(SOURCE_ACCOUNT),
                "Full source account number appeared in logs"
        );
    }
}
