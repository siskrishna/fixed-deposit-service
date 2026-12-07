package com.eightbyte.fd.deposit.exception;

public class BankUnavailableException extends RuntimeException {

    public BankUnavailableException() {
        super("Bank system is unavailable");
    }

    public BankUnavailableException(Throwable cause) {
        super("Bank system is unavailable", cause);
    }
}