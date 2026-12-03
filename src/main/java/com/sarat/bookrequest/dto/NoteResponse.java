package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestNote;

import java.time.LocalDateTime;

/** One admin note on a book request. */
public record NoteResponse(
        Long id,
        String authorName,
        String text,
        LocalDateTime createdAt
) {
    public static NoteResponse from(RequestNote note) {
        return new NoteResponse(
                note.getId(),
                note.getAuthorName(),
                note.getText(),
                note.getCreatedAt());
    }
}
