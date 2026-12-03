package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Bulk update of many requests at once. Only the non-null fields are
 * applied: status, pagesDelivered and/or priority.
 */
public record BulkUpdateRequest(
        @NotEmpty(message = "ids must not be empty") List<Long> ids,
        RequestStatus status,
        @Min(value = 0, message = "pagesDelivered cannot be negative") Integer pagesDelivered,
        Boolean priority
) {
}
