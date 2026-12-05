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
        long totalPagesDelivered,
        long translation,
        long pdfGeneration
) {
    /** Pre-translation/pdfGeneration signature kept for older call sites. */
    public RequestSummaryResponse(
            long totalRequests,
            long notStarted,
            long inProgress,
            long ocr,
            long completed,
            long rejected,
            long totalPagesRequested,
            long totalPagesDelivered) {
        this(totalRequests, notStarted, inProgress, ocr, completed, rejected,
                totalPagesRequested, totalPagesDelivered, 0, 0);
    }
}
