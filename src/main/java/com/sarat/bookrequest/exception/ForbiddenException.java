package com.sarat.bookrequest.exception;

/** 403 — authenticated but not allowed (e.g. disabled account). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
