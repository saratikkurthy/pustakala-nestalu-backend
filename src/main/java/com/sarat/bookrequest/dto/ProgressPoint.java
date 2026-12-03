package com.sarat.bookrequest.dto;

import java.time.LocalDateTime;

/**
 * One point on a request's pages-delivered-over-time sparkline:
 * the total pages delivered as of {@code date}.
 */
public record ProgressPoint(
        LocalDateTime date,
        int pages
) {
}
