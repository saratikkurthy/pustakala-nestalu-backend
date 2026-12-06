package com.sarat.bookrequest.dto;

/** The admin's per-phase daily page targets; null when unset. */
public record PhaseTargetsResponse(
        Integer ocrPages,
        Integer translationPages
) {
}
