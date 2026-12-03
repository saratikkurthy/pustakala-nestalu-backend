package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestStatus;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(
        @NotNull(message = "status is required") RequestStatus status
) {
}
