package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateNoteRequest(
        @NotBlank(message = "text is required")
        @Size(max = 2000, message = "text must be at most 2000 characters") String text
) {
}
