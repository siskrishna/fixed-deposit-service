
# Fixed Deposit Creation with Safe Retries

A Spring Boot REST API that creates fixed deposits through a simulated banking system while ensuring idempotency, safe retries, timeout recovery and secure logging.

Developed as part of the 8Byte Java Engineering Assignment.

## Technology Stack

- Java 21
- Spring Boot 4.0.10
- Spring MVC
- Spring RestClient
- Jakarta Bean Validation
- Maven
- JUnit 5
- Mockito
- In-memory storage for the fake bank

## Key Features

- Fixed deposit creation and status enquiry
- Deterministic transaction reference generation
- Idempotent request processing
- Duplicate deposit prevention
- Configurable HTTP timeouts
- Safe recovery after bank timeouts
- Custom circuit breaker
- Centralized exception handling
- Request validation
- Source account masking
- Secure request logging
- 11 integration test scenarios

## Architecture

```text
Client / Postman
       |
       v
DepositController
       |
       v
DepositService
       |
       v
BankConnector
       |
       v
BankCircuitBreaker
       |
       v
Spring RestClient
       |
       | HTTP
       v
FakeBankController
       |
       v
FakeBankService
       |
       v
In-memory Transaction Store
```

The deposit service communicates with the fake bank
through HTTP rather than direct Java method calls.

The bank's transaction records are the source of truth.

## Project Structure

```text
src/main/java/com/eightbyte/fd/
├── config/
├── deposit/
│   ├── circuitbreaker/
│   ├── connector/
│   ├── controller/
│   ├── dto/
│   ├── exception/
│   ├── filter/
│   ├── service/
│   └── util/
└── fakebank/
    ├── controller/
    ├── model/
    └── service/

src/test/java/com/eightbyte/fd/
└── DepositIntegrationTest.java
```

## Prerequisites

- JDK 21
- Git
- Maven Wrapper (included in the repository)

## Running the Application

Clone the repository and navigate to the project directory.

```bash
cd fixed-deposit-service
chmod +x mvnw
./mvnw clean install
./mvnw spring-boot:run
```

The application runs at:

http://localhost:8080

No external database is required.

## API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | /v1/deposits | Create a fixed deposit |
| GET | /v1/deposits/{transactionRef} | Check deposit status |
| POST | /fake-bank/fd | Simulated bank creation API |
| GET | /fake-bank/transactions/{transactionRef} | Simulated bank status API |

## Request Validation

| Field | Validation |
|-------|------------|
| customerRef | Required |
| sourceAccount | 9 to 18 digits |
| amount | Whole number, minimum 10 |
| tenureMonths | Between 6 and 60 |
| Idempotency-Key | Required header |
| X-Client-Id | Required header |

## Sample API Calls

### Scenario 1: Successful FD Creation

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: request-001" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 25000,
    "tenureMonths": 12
  }'
```

Expected HTTP status: 200

Example response:

```json
{
  "transactionRef": "FD1a2b3c4d5e6f7a8b9c",
  "status": "SUCCESS",
  "fdAccountNumber": "FD9000001234",
  "reasonCode": null,
  "maskedSourceAccount": "XXXXXXXX7890"
}
```

### Scenario 4: Bank Timeout

The fake bank records a successful transaction before
waiting five seconds to respond.

The deposit service has a two-second read timeout.

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: timeout-001" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 999,
    "tenureMonths": 12
  }'
```

Expected HTTP status: 202 Accepted

Example response:

```json
{
  "transactionRef": "FD1a2b3c4d5e6f7a8b9c",
  "status": "PENDING",
  "fdAccountNumber": null,
  "reasonCode": null,
  "maskedSourceAccount": "XXXXXXXX7890"
}
```

PENDING does not mean the deposit has failed.
It means the final bank response is not yet known.

### Scenario 5: Safe Retry After Timeout

Repeat the previous request using the same client ID
and idempotency key.

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: timeout-001" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 999,
    "tenureMonths": 12
  }'
```

Expected HTTP status: 200

Expected status: SUCCESS

The service retrieves the existing transaction from
the bank without issuing another create request.

Use fresh idempotency keys when repeating these
demonstrations from the beginning.

### Check Transaction Status

Replace TRANSACTION_REF with the reference returned
by the create API.

```bash
curl -i http://localhost:8080/v1/deposits/TRANSACTION_REF
```

## Fake Bank Test Triggers

| Amount | Behaviour | HTTP Status |
|--------|-----------|-------------|
| 25000 | Normal success | 200 |
| 13 | Insufficient funds | 200 |
| 500 | Bank unavailable | 503 |
| 999 | Slow bank response | 202 on initial deposit request |

## Idempotency Strategy

The transaction reference is generated deterministically
using the client ID and idempotency key.

Input:

```text
clientId + ":" + idempotencyKey
```

A name-based UUID is generated and the transaction
reference consists of the prefix FD followed by the
first 18 hexadecimal characters of the UUID.

The resulting reference is exactly 20 characters long.

Before creating a deposit, the service always checks
whether the transaction already exists at the bank.

If found, the existing result is returned.

If not found, the bank creation API is called.

The service does not automatically retry FD creation.

## Circuit Breaker

The circuit breaker protects the application from
repeated bank failures.

States:

- CLOSED: Bank requests are permitted.
- OPEN: Bank requests are blocked.
- HALF_OPEN: A recovery probe is permitted.

After five qualifying failures, the circuit breaker
opens for 30 seconds.

While open, requests return HTTP 503 with
BANK_UNAVAILABLE and rejectType SOFT.

A normal transaction-not-found response is treated
as neutral because it is an expected part of the
deposit creation workflow.

## Error Handling

The application uses a standardized error response.

```json
{
  "reasonCode": "BANK_UNAVAILABLE",
  "message": "Bank system is unavailable",
  "rejectType": "SOFT",
  "transactionRef": "FD1a2b3c4d5e6f7a8b9c",
  "errors": []
}
```

SOFT indicates that retrying may help.

HARD indicates that the request must be corrected
before retrying.

## Secure Logging

Application logs include:

- Transaction reference
- Request outcome
- HTTP status
- Execution duration

Example:

```text
transactionRef=FD1a2b3c4d5e6f7a8b9c outcome=SUCCESS httpStatus=200 durationMs=10
```

Full source account numbers and request bodies are
not intentionally logged.

Source accounts are masked in API responses, retaining
only the last four digits.

## Configuration

The following properties can be modified in
src/main/resources/application.properties:

```properties
server.port=8080

bank.base-url=http://localhost:8080/fake-bank
bank.connect-timeout-ms=2000
bank.read-timeout-ms=2000

deposit.minimum-amount=10

bank.circuit-breaker.failure-threshold=5
bank.circuit-breaker.open-duration-seconds=30
```

## Automated Testing

Run all tests:

```bash
./mvnw clean test
```

Run deposit integration tests:

```bash
./mvnw clean test -Dtest=DepositIntegrationTest
```

The integration test suite covers:

1. Successful fixed deposit creation
2. Duplicate request prevention
3. Insufficient funds and safe retry
4. Bank timeout handling
5. Recovery after timeout
6. Bank unavailability
7. Circuit breaker activation
8. Invalid tenure validation
9. Missing idempotency key
10. Unknown transaction reference
11. Secure logging and account masking

Integration tests use a separate HTTP port (18080)
and Mockito spies to verify bank interactions.

## Concurrent Requests

If two requests with the same client ID and
idempotency key arrive simultaneously, both may
initially receive a not-found response from the bank.

Both requests generate the same transaction reference.

The bank must atomically enforce transaction reference
uniqueness to prevent duplicate deposits.

The deposit service handles duplicate transaction
conflicts by querying the existing bank transaction.

In production, durable bank-side uniqueness constraints
would be essential. Distributed coordination could
additionally reduce redundant concurrent create calls.

## Assumptions and Limitations

- The caller reuses the same idempotency key when
  retrying the same logical request.
- A key is not reused for a different deposit.
- The fake bank is an in-memory simulation.
- Bank transaction records are lost when the
  application restarts.
- Circuit breaker state is maintained locally.
- HTTP 404 during bank status lookup is an expected
  business outcome, not a bank availability failure.
- Authentication and authorization are outside the
  scope of this assignment.
- Optional automatic retry of status reads is not
  implemented.
- Response examples contain illustrative references.

## Author

Krishnasis Tripathy
