package com.sarat.bookrequest.exception;

/** 401 — bad credentials or missing/invalid token. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
