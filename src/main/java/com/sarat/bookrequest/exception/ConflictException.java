package com.sarat.bookrequest.exception;

/** 409 — conflicts with existing data (e.g. duplicate loginId). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
