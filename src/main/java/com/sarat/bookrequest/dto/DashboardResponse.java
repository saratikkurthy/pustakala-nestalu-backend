package com.sarat.bookrequest.dto;

import java.util.List;

/** Admin dashboard: progress counts, page totals, per-user summary,
 *  recent requests and a monthly trend. */
public record DashboardResponse(
        long totalRequests,
        long notStarted,
        long inProgress,
        long ocr,
        long completed,
        long rejected,
        long totalPagesRequested,
        long totalPagesDelivered,
        long totalUsers,
        long activeUsers,
        int completionPercent,
        int pagesPercent,
        List<UserSummary> users,
        List<AdminBookRequestResponse> recentRequests,
        List<MonthCount> monthly,
        List<MonthPages> monthlyPages,
        Double avgCompletionDays,
        long pendingPages,
        List<AdminBookRequestResponse> oldestPending,
        long overdueCount,
        List<AdminBookRequestResponse> overdueRequests,
        List<AdminBookRequestResponse> dueThisWeek,
        List<AdminBookRequestResponse> updatedToday,
        long staleCount,
        List<AdminBookRequestResponse> staleRequests,
        List<CategoryCount> categoryCounts,
        List<LanguageCount> languageCounts
) {
    /** Requests grouped by category (uncategorized shown as "Other"). */
    public record CategoryCount(
            String category,
            long total,
            long completed
    ) {
    }

    /** Requests grouped by book language (unset shown as "Other"). */
    public record LanguageCount(
            String language,
            long total,
            long completed
    ) {
    }
    /** One row of the per-user progress table. */
    public record UserSummary(
            String loginId,
            String displayName,
            long total,
            long notStarted,
            long inProgress,
            long ocr,
            long completed,
            long rejected,
            long pagesRequested,
            long pagesDelivered
    ) {
    }

    /** Requests received in one calendar month (by request date). */
    public record MonthCount(String month, long count) {
    }

    /** Pages requested vs delivered for requests of one calendar month. */
    public record MonthPages(String month, long pagesRequested, long pagesDelivered) {
    }
}
