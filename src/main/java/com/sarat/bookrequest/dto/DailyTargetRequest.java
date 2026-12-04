package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Min;

/**
 * Set (or clear) the daily page-delivery target. pages must be ≥ 0;
 * 0 (or null) clears the target.
 */
public record DailyTargetRequest(
        @Min(value = 0, message = "pages cannot be negative") Integer pages
) {
}
