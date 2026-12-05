package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Bulk update of many requests at once. Only the non-null fields are
 * applied: status, pagesDelivered, priority, dueDate and/or category.
 * A blank category string clears the category. addPages is relative:
 * it is added to each request's current pagesDelivered (floored at 0)
 * and may be negative to correct an over-count. pagesOcr /
 * pagesTranslated are the absolute per-phase counts, and
 * addOcrPages / addTranslatedPages their relative counterparts
 * (applied after the absolute value, floored at 0).
 */
public record BulkUpdateRequest(
        @NotEmpty(message = "ids must not be empty") List<Long> ids,
        RequestStatus status,
        @Min(value = 0, message = "pagesDelivered cannot be negative") Integer pagesDelivered,
        Boolean priority,
        LocalDateTime dueDate,
        @Size(max = 80, message = "category must be at most 80 characters") String category,
        Integer addPages,
        @Min(value = 0, message = "pagesOcr cannot be negative") Integer pagesOcr,
        Integer addOcrPages,
        @Min(value = 0, message = "pagesTranslated cannot be negative") Integer pagesTranslated,
        Integer addTranslatedPages
) {
    /** Pre-phase-pages signature kept for existing call sites. */
    public BulkUpdateRequest(List<Long> ids, RequestStatus status, Integer pagesDelivered,
                             Boolean priority, LocalDateTime dueDate, String category,
                             Integer addPages) {
        this(ids, status, pagesDelivered, priority, dueDate, category, addPages,
                null, null, null, null);
    }

    /** Pre-addPages signature kept for existing call sites. */
    public BulkUpdateRequest(List<Long> ids, RequestStatus status, Integer pagesDelivered,
                             Boolean priority, LocalDateTime dueDate, String category) {
        this(ids, status, pagesDelivered, priority, dueDate, category, null,
                null, null, null, null);
    }
}
