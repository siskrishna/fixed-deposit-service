package com.eightbyte.fd.deposit.circuitbreaker;

import com.eightbyte.fd.deposit.exception.BankUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BankCircuitBreaker {

    private enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final int failureThreshold;
    private final long openDurationMillis;

    private int failureCount = 0;
    private long openedAt = 0;
    private long generation = 0;
    private State state = State.CLOSED;

    public BankCircuitBreaker(
            @Value("${bank.circuit-breaker.failure-threshold}")
            int failureThreshold,

            @Value("${bank.circuit-breaker.open-duration-seconds}")
            long openDurationSeconds) {

        this.failureThreshold = failureThreshold;
        this.openDurationMillis = openDurationSeconds * 1000;
    }

    public synchronized long beforeCall() {

        if (state == State.OPEN) {

            long elapsed = System.currentTimeMillis() - openedAt;

            if (elapsed < openDurationMillis) {
                throw new BankUnavailableException();
            }

            state = State.HALF_OPEN;
            return ++generation;
        }

        if (state == State.HALF_OPEN) {
            throw new BankUnavailableException();
        }

        return generation;
    }

    public synchronized void recordSuccess(long permit) {

        if (permit != generation || state == State.OPEN) {
            return;
        }

        if (state == State.HALF_OPEN) {
            generation++;
        }

        failureCount = 0;
        openedAt = 0;
        state = State.CLOSED;
    }

    public synchronized void recordFailure(long permit) {

        if (permit != generation || state == State.OPEN) {
            return;
        }

        failureCount++;

        if (state == State.HALF_OPEN
                || failureCount >= failureThreshold) {

            state = State.OPEN;
            openedAt = System.currentTimeMillis();
            generation++;
        }
    }

    public synchronized void recordNeutral(long permit) {

        if (permit != generation) {
            return;
        }

        if (state == State.HALF_OPEN) {
            recordSuccess(permit);
        }
    }

    public synchronized String getState() {
        return state.name();
    }

    public synchronized int getFailureCount() {
        return failureCount;
    }
}