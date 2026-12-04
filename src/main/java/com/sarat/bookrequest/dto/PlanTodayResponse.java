package com.sarat.bookrequest.dto;

import java.util.List;

/**
 * "Plan my day": open books picked in worklist priority order until
 * their remaining pages reach the target. plannedPages is the sum of
 * remaining pages (requested − delivered, floored at 0) of the
 * included books.
 */
public record PlanTodayResponse(
        int targetPages,
        int plannedPages,
        List<AdminBookRequestResponse> requests
) {
}
