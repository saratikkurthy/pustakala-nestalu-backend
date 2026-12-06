package com.sarat.bookrequest.dto;

import java.time.LocalDateTime;

/**
 * A completed book that an open request could reuse: same (fuzzy)
 * title, already finished for someone else, with a book link and/or
 * attached files to copy over. Shown on admin cards so the admin can
 * complete the duplicate request without redoing the work.
 */
public record ReuseCandidateResponse(
        Long sourceId,
        String title,
        String ownerName,
        LocalDateTime completedDate,
        String bookLink
) {
}
