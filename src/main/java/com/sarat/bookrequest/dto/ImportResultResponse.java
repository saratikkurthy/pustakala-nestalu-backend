package com.sarat.bookrequest.dto;

import java.util.List;

/** Result of a CSV bulk import: counts plus one entry per failed row. */
public record ImportResultResponse(
        int imported,
        int failed,
        List<ImportRowError> errors
) {
    /** row = line number in the CSV file (the header is line 1). */
    public record ImportRowError(int row, String message) {
    }
}
