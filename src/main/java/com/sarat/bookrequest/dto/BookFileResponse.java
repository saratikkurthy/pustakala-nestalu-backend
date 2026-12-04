package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.BookFile;

/** One file/link attached to a book request. */
public record BookFileResponse(
        Long id,
        String label,
        String url
) {
    public static BookFileResponse from(BookFile file) {
        return new BookFileResponse(
                file.getId(),
                file.getLabel(),
                file.getUrl());
    }
}
