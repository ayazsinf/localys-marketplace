package com.localys.marketplace.exceptions;

import org.springframework.http.HttpStatus;

/**
 * A request refused because of the state of an account: suspended, closed, or not closable yet.
 * Carries the API error code and status so the handler does not have to parse messages.
 */
public class AccountException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public AccountException(String code, HttpStatus status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static AccountException suspended() {
        return new AccountException("ACCOUNT_SUSPENDED", HttpStatus.FORBIDDEN, "This account has been suspended.");
    }

    public static AccountException deleted() {
        return new AccountException("ACCOUNT_DELETED", HttpStatus.FORBIDDEN, "This account has been closed.");
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
