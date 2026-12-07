package com.eightbyte.fd.deposit.exception;

public class BankTimeoutException extends RuntimeException {

    public BankTimeoutException(Throwable cause) {
        super("Bank response timed out", cause);
    }
}