package com.sarat.bookrequest.dto;

import java.time.Instant;

/**
 * One currently-online user for the admin "Online now" view.
 * lastSeenAt is the last heartbeat instant (ISO-8601 in JSON);
 * secondsAgo is how long before the response that was.
 */
public record OnlineUserResponse(
        Long id,
        String loginId,
        String displayName,
        String role,
        Instant lastSeenAt,
        long secondsAgo
) {
}
