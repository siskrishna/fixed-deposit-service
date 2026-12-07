package com.eightbyte.fd.deposit.filter;

import com.eightbyte.fd.deposit.util.TransactionRefGenerator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Component
public class DepositLoggingFilter extends OncePerRequestFilter {

    private static final Logger log =
            LoggerFactory.getLogger(DepositLoggingFilter.class);

    private final TransactionRefGenerator refGenerator;

    public DepositLoggingFilter(
            TransactionRefGenerator refGenerator) {

        this.refGenerator = refGenerator;
    }

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request) {

        String path = request.getServletPath();

        return !path.equals("/v1/deposits")
                && !path.startsWith("/v1/deposits/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        long startTime = System.nanoTime();

        String transactionRef =
                resolveTransactionRef(request);

        boolean completed = false;

        try {

            filterChain.doFilter(request, response);
            completed = true;

        } finally {

            long durationMs = TimeUnit.NANOSECONDS
                    .toMillis(System.nanoTime() - startTime);

            int httpStatus = completed
                    ? response.getStatus()
                    : 500;

            Object outcomeAttribute =
                    request.getAttribute("depositOutcome");

            String outcome = outcomeAttribute != null
                    ? outcomeAttribute.toString()
                    : resolveOutcome(httpStatus);

            log.info(
                    "transactionRef={} outcome={} httpStatus={} durationMs={}",
                    transactionRef,
                    outcome,
                    httpStatus,
                    durationMs
            );
        }
    }

    private String resolveTransactionRef(
            HttpServletRequest request) {

        if ("POST".equals(request.getMethod())) {

            String clientId =
                    request.getHeader("X-Client-Id");

            String idempotencyKey =
                    request.getHeader("Idempotency-Key");

            if (clientId != null
                    && !clientId.isBlank()
                    && idempotencyKey != null
                    && !idempotencyKey.isBlank()) {

                return refGenerator.generate(
                        clientId,
                        idempotencyKey
                );
            }
        }

        if ("GET".equals(request.getMethod())) {

            String path = request.getServletPath();

            String ref = path.substring(
                    path.lastIndexOf("/") + 1);

            if (ref.matches("FD[0-9a-fA-F]{18}")) {
                return ref;
            }
        }

        return "N/A";
    }

    private String resolveOutcome(int status) {

        return switch (status) {

            case 200 -> "OK";
            case 202 -> "PENDING";
            case 400 -> "VALIDATION_ERROR";
            case 404 -> "NOT_FOUND";
            case 503 -> "BANK_UNAVAILABLE";
            default -> "HTTP_" + status;
        };
    }
}