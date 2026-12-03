package com.sarat.bookrequest.dto;

/** Uniform error body returned by every endpoint: {"error": "..."}. */
public record ErrorResponse(String error) {
}
