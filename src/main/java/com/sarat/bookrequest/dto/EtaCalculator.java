package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Rough completion estimate from the delivery pace so far:
 * pages delivered per day since the request date, applied to the
 * pages still remaining. Null when there is nothing to estimate from.
 */
final class EtaCalculator {

    private EtaCalculator() {
    }

    static LocalDateTime estimate(BookRequest request) {
        if (request.getStatus() != RequestStatus.IN_PROGRESS
                && request.getStatus() != RequestStatus.OCR
                && request.getStatus() != RequestStatus.TRANSLATION
                && request.getStatus() != RequestStatus.PDF_GENERATION) {
            return null;
        }
        Integer requested = request.getPagesRequested();
        int delivered = request.getPagesDelivered();
        if (requested == null || delivered <= 0 || delivered >= requested) {
            return null;
        }
        LocalDateTime start = request.getRequestDate();
        if (start == null) {
            return null;
        }
        double days = Math.max(1.0, Duration.between(start, LocalDateTime.now()).toHours() / 24.0);
        double pacePerDay = delivered / days;
        if (pacePerDay <= 0) {
            return null;
        }
        double remainingDays = (requested - delivered) / pacePerDay;
        return LocalDateTime.now().plusDays(Math.max(1, Math.round(remainingDays)));
    }
}
