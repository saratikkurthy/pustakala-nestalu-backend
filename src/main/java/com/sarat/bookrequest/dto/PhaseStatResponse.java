package com.sarat.bookrequest.dto;

/**
 * One pipeline phase in the bottleneck view: how many books sit in
 * the phase right now, the average number of days books spend in it
 * (from STATUS_CHANGED history; books still in the phase count up to
 * now), how many books the average is based on, and — for the OCR /
 * Translation phases — the pages still to process there.
 * avgDaysInPhase is null when no book has been measured yet.
 */
public record PhaseStatResponse(
        String status,
        long currentCount,
        Double avgDaysInPhase,
        long booksMeasured,
        long pagesRemaining
) {
}
