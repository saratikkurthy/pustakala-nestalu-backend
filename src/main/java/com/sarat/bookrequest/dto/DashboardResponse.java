package com.sarat.bookrequest.dto;

import java.util.List;

/** Admin dashboard: progress counts, page totals, per-user summary,
 *  recent requests and a monthly trend. */
public record DashboardResponse(
        long totalRequests,
        long notStarted,
        long inProgress,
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
        List<MonthCount> monthly
) {
    /** One row of the per-user progress table. */
    public record UserSummary(
            String loginId,
            String displayName,
            long total,
            long notStarted,
            long inProgress,
            long completed,
            long rejected,
            long pagesRequested,
            long pagesDelivered
    ) {
    }

    /** Requests received in one calendar month (by request date). */
    public record MonthCount(String month, long count) {
    }
}
