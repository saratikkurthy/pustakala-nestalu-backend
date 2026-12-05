package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.OnlineUserResponse;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Who is online" presence tracking. Purely in-memory (no DB
 * changes): the frontend sends a heartbeat every ~30 seconds while
 * a user is logged in, and a user counts as online when their last
 * heartbeat is within {@link #ONLINE_WINDOW}. Presence resets when
 * the backend restarts, which is fine — heartbeats rebuild it within
 * seconds.
 */
@Service
public class PresenceService {

    /** A user is online if seen within this window. */
    static final Duration ONLINE_WINDOW = Duration.ofSeconds(90);

    private final ConcurrentHashMap<Long, Instant> lastSeenByUser =
            new ConcurrentHashMap<>();
    private final Clock clock;
    private final AppUserRepository userRepository;

    @Autowired
    public PresenceService(AppUserRepository userRepository) {
        this(Clock.systemUTC(), userRepository);
    }

    PresenceService(Clock clock, AppUserRepository userRepository) {
        this.clock = clock;
        this.userRepository = userRepository;
    }

    /** Record a heartbeat for the given user (null ids are ignored). */
    public void heartbeat(Long userId) {
        if (userId == null) {
            return;
        }
        Instant now = clock.instant();
        lastSeenByUser.put(userId, now);
        prune(now);
    }

    /** Last heartbeat instant for the user, or null if never seen. */
    public Instant lastSeen(Long userId) {
        if (userId == null) {
            return null;
        }
        return lastSeenByUser.get(userId);
    }

    /** True when the user's last heartbeat is within the window. */
    public boolean isOnline(Long userId) {
        Instant seen = lastSeen(userId);
        return seen != null
                && !seen.isBefore(clock.instant().minus(ONLINE_WINDOW));
    }

    /** Ids of all users seen within the window. */
    public Set<Long> onlineUserIds() {
        return onlineSnapshot(clock.instant()).keySet();
    }

    /**
     * Online users with display details, sorted by name. Ids whose
     * account no longer exists or is disabled are skipped.
     */
    public List<OnlineUserResponse> listOnlineUsers() {
        Instant now = clock.instant();
        Map<Long, Instant> online = onlineSnapshot(now);
        if (online.isEmpty()) {
            return List.of();
        }
        return userRepository.findAllById(online.keySet()).stream()
                .filter(AppUser::isEnabled)
                .map(user -> {
                    Instant seen = online.get(user.getId());
                    long secondsAgo = seen == null ? 0
                            : Math.max(0, Duration.between(seen, now).getSeconds());
                    return new OnlineUserResponse(
                            user.getId(),
                            user.getLoginId(),
                            user.getDisplayName(),
                            user.getRole() == null ? null : user.getRole().name(),
                            seen,
                            secondsAgo);
                })
                .sorted(Comparator.comparing(
                        OnlineUserResponse::displayName,
                        Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    /** Copy of the entries still within the online window. */
    private Map<Long, Instant> onlineSnapshot(Instant now) {
        prune(now);
        Instant cutoff = now.minus(ONLINE_WINDOW);
        Map<Long, Instant> snapshot = new HashMap<>();
        lastSeenByUser.forEach((id, seen) -> {
            if (!seen.isBefore(cutoff)) {
                snapshot.put(id, seen);
            }
        });
        return snapshot;
    }

    /** Drop entries older than the window so the map stays small. */
    private void prune(Instant now) {
        Instant cutoff = now.minus(ONLINE_WINDOW);
        lastSeenByUser.values().removeIf(seen -> seen.isBefore(cutoff));
    }
}
