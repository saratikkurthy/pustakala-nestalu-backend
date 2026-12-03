package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestNote;

import java.time.LocalDateTime;

/** One note in a book request's conversation thread (admin or user). */
public record NoteResponse(
        Long id,
        String author,
        String authorName,
        String text,
        LocalDateTime createdAt
) {
    public static NoteResponse from(RequestNote note) {
        return new NoteResponse(
                note.getId(),
                note.getAuthor() == null ? "ADMIN" : note.getAuthor(),
                note.getAuthorName(),
                note.getText(),
                note.getCreatedAt());
    }
}
