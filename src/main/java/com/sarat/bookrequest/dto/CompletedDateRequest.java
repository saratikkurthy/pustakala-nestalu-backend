package com.sarat.bookrequest.dto;

import java.time.LocalDate;

/** Admin sets (or clears, with null) the completed date of a request. */
public record CompletedDateRequest(LocalDate completedDate) {
}
