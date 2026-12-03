package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotNull;

/** Toggle a request's priority flag. */
public record PriorityRequest(
        @NotNull(message = "priority is required") Boolean priority
) {
}
