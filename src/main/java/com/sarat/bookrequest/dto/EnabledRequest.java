package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotNull;

public record EnabledRequest(
        @NotNull(message = "enabled is required") Boolean enabled
) {
}
