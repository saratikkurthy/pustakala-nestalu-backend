package com.sarat.bookrequest.dto;

/** The admin's daily page-delivery target; null when no target is set. */
public record DailyTargetResponse(
        Integer pages
) {
}
