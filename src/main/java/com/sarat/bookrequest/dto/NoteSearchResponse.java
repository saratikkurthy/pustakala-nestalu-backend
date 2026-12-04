package com.sarat.bookrequest.dto;

import java.util.List;

/** Request ids whose notes contain the searched text. */
public record NoteSearchResponse(
        List<Long> requestIds
) {
}
