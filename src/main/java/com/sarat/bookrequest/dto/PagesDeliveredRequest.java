package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PagesDeliveredRequest(
        @NotNull(message = "pagesDelivered is required")
        @Min(value = 0, message = "pagesDelivered cannot be negative") Integer pagesDelivered
) {
}
