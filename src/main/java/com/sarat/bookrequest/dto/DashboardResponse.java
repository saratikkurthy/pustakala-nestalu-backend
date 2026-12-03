package com.sarat.bookrequest.dto;

/** Admin dashboard: request progress counts and page totals. */
public record DashboardResponse(
        long totalRequests,
        long notStarted,
        long inProgress,
        long completed,
        long rejected,
        long totalPagesRequested,
        long totalPagesDelivered,
        long totalUsers,
        long activeUsers
) {
}
