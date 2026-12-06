package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Min;

/**
 * Set (or clear) the per-phase daily page targets. Each field is
 * applied independently: null leaves that target unchanged, 0 clears
 * it, a positive value sets it. Values must be ≥ 0.
 */
public record PhaseTargetsRequest(
        @Min(value = 0, message = "ocrPages cannot be negative") Integer ocrPages,
        @Min(value = 0, message = "translationPages cannot be negative") Integer translationPages
) {
}
