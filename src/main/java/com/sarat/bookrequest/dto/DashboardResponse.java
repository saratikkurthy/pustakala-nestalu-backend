package com.sarat.bookrequest.dto;

import java.time.LocalDate;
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
        List<LanguageCount> languageCounts,
        Forecast forecast,
        Integer dailyTargetPages,
        int pagesDeliveredToday,
        LocalDate rangeFrom,
        LocalDate rangeTo,
        Trends trends,
        long translation,
        long pdfGeneration,
        long totalPagesOcr,
        long totalPagesTranslated,
        int pagesOcrToday,
        int pagesTranslatedToday,
        Integer dailyOcrTarget,
        Integer dailyTranslationTarget
) {
    /** Pre-forecast constructor kept for older call sites and tests. */
    public DashboardResponse(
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
            List<LanguageCount> languageCounts) {
        this(totalRequests, notStarted, inProgress, ocr, completed, rejected,
                totalPagesRequested, totalPagesDelivered, totalUsers, activeUsers,
                completionPercent, pagesPercent, users, recentRequests, monthly,
                monthlyPages, avgCompletionDays, pendingPages, oldestPending,
                overdueCount, overdueRequests, dueThisWeek, updatedToday,
                staleCount, staleRequests, categoryCounts, languageCounts,
                null, null, 0, null, null, null, 0, 0, 0, 0, 0, 0, null, null);
    }

    /** Pre-daily-target constructor kept for older call sites and tests. */
    public DashboardResponse(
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
            List<LanguageCount> languageCounts,
            Forecast forecast) {
        this(totalRequests, notStarted, inProgress, ocr, completed, rejected,
                totalPagesRequested, totalPagesDelivered, totalUsers, activeUsers,
                completionPercent, pagesPercent, users, recentRequests, monthly,
                monthlyPages, avgCompletionDays, pendingPages, oldestPending,
                overdueCount, overdueRequests, dueThisWeek, updatedToday,
                staleCount, staleRequests, categoryCounts, languageCounts,
                forecast, null, 0, null, null, null, 0, 0, 0, 0, 0, 0, null, null);
    }

    /** Pre-range/trends constructor kept for older call sites and tests. */
    public DashboardResponse(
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
            List<LanguageCount> languageCounts,
            Forecast forecast,
            Integer dailyTargetPages,
            int pagesDeliveredToday) {
        this(totalRequests, notStarted, inProgress, ocr, completed, rejected,
                totalPagesRequested, totalPagesDelivered, totalUsers, activeUsers,
                completionPercent, pagesPercent, users, recentRequests, monthly,
                monthlyPages, avgCompletionDays, pendingPages, oldestPending,
                overdueCount, overdueRequests, dueThisWeek, updatedToday,
                staleCount, staleRequests, categoryCounts, languageCounts,
                forecast, dailyTargetPages, pagesDeliveredToday, null, null, null,
                0, 0, 0, 0, 0, 0, null, null);
    }

    /**
     * Weekly KPI trends for the last 8 weeks (Monday-start, current
     * week last): weekLabels are the Monday dates (yyyy-MM-dd),
     * newRequests bucketed by request date, completed by completed
     * date, pagesDelivered by PAGES_UPDATED event deltas.
     */
    public record Trends(
            List<String> weekLabels,
            List<Long> newRequests,
            List<Long> completed,
            List<Long> pagesDelivered
    ) {
    }

    /**
     * Queue completion forecast: recent delivery pace (pages/day over
     * the last 30 days, from COMPLETED books) and the date the pending
     * pages clear at that pace. estimatedClearDate is null when there
     * is no recent pace to forecast from.
     */
    public record Forecast(
            double pagesPerDay,
            long pendingPages,
            LocalDate estimatedClearDate
    ) {
    }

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
            long translation,
            long pdfGeneration,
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
