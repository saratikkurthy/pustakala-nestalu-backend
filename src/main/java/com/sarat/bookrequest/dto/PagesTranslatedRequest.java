package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PagesTranslatedRequest(
        @NotNull(message = "pagesTranslated is required")
        @Min(value = 0, message = "pagesTranslated cannot be negative") Integer pagesTranslated
) {
}
