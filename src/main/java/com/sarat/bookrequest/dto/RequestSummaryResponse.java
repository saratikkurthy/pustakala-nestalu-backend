package com.sarat.bookrequest.dto;

/**
 * Overall request counts shown to every logged-in user (counts only —
 * no other user's request details are exposed).
 */
public record RequestSummaryResponse(
        long totalRequests,
        long notStarted,
        long inProgress,
        long ocr,
        long completed,
        long rejected,
        long totalPagesRequested,
        long totalPagesDelivered
) {
}
