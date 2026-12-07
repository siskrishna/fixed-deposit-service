package com.eightbyte.fd.deposit.connector;

import com.eightbyte.fd.deposit.circuitbreaker.BankCircuitBreaker;
import com.eightbyte.fd.deposit.exception.BankTimeoutException;
import com.eightbyte.fd.deposit.exception.BankUnavailableException;
import com.eightbyte.fd.fakebank.model.BankFdRequest;
import com.eightbyte.fd.fakebank.model.BankFdResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.util.Locale;
import java.util.Optional;

@Component
public class BankConnector {

    private final RestClient bankRestClient;
    private final BankCircuitBreaker circuitBreaker;

    public BankConnector(
            RestClient bankRestClient,
            BankCircuitBreaker circuitBreaker) {

        this.bankRestClient = bankRestClient;
        this.circuitBreaker = circuitBreaker;
    }

    public BankFdResponse createFd(BankFdRequest request) {

        long permit = circuitBreaker.beforeCall();

        try {

            BankFdResponse response = bankRestClient.post()
                    .uri("/fd")
                    .body(request)
                    .retrieve()
                    .body(BankFdResponse.class);

            circuitBreaker.recordSuccess(permit);

            return response;

        } catch (HttpClientErrorException e) {

            circuitBreaker.recordNeutral(permit);

            throw e;

        } catch (RestClientException e) {

            circuitBreaker.recordFailure(permit);

            // Handle read timeout even when wrapped
            // inside RestClientException

            if (isReadTimeout(e)) {
                throw new BankTimeoutException(e);
            }

            throw new BankUnavailableException(e);

        } catch (RuntimeException e) {

            circuitBreaker.recordNeutral(permit);

            throw e;
        }
    }

    public Optional<BankFdResponse> getTransaction(
            String transactionRef) {

        long permit = circuitBreaker.beforeCall();

        try {

            BankFdResponse response = bankRestClient.get()
                    .uri("/transactions/{transactionRef}",
                            transactionRef)
                    .retrieve()
                    .body(BankFdResponse.class);

            circuitBreaker.recordSuccess(permit);

            return Optional.ofNullable(response);

        } catch (HttpClientErrorException.NotFound e) {

            circuitBreaker.recordNeutral(permit);

            return Optional.empty();

        } catch (RestClientException e) {

            circuitBreaker.recordFailure(permit);

            throw new BankUnavailableException(e);

        } catch (RuntimeException e) {

            circuitBreaker.recordNeutral(permit);

            throw e;
        }
    }

    private boolean isReadTimeout(Throwable exception) {

        Throwable cause = exception;

        while (cause != null) {

            if (cause instanceof HttpConnectTimeoutException) {
                return false;
            }

            if (cause instanceof SocketTimeoutException) {

                String message = cause.getMessage();

                return message != null
                        && message.toLowerCase(Locale.ROOT)
                        .contains("read timed out");
            }

            if (cause instanceof HttpTimeoutException) {
                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }
}