package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PagesOcrRequest(
        @NotNull(message = "pagesOcr is required")
        @Min(value = 0, message = "pagesOcr cannot be negative") Integer pagesOcr
) {
}
