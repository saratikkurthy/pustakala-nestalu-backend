package com.sarat.bookrequest.exception;

/** 400 — the request itself is invalid (beyond bean-validation failures). */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
