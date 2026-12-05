package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.OnlineUserResponse;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PresenceServiceTest {

    /** Test clock whose instant can be advanced by hand (no sleeps). */
    private static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant start) {
            this.instant = start;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @Mock
    private AppUserRepository userRepository;

    private MutableClock clock;
    private PresenceService presenceService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-04T12:00:00Z"));
        presenceService = new PresenceService(clock, userRepository);
    }

    private AppUser user(long id, String loginId, String displayName, Role role) {
        AppUser user = new AppUser(
                loginId, displayName, loginId + "@example.com", "hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void heartbeat_recordsLastSeen() {
        presenceService.heartbeat(1L);

        assertEquals(Instant.parse("2026-12-04T12:00:00Z"),
                presenceService.lastSeen(1L));
        assertTrue(presenceService.isOnline(1L));
    }

    @Test
    void heartbeat_refreshesLastSeen() {
        presenceService.heartbeat(1L);
        clock.advance(Duration.ofSeconds(60));
        presenceService.heartbeat(1L);

        assertEquals(Instant.parse("2026-12-04T12:01:00Z"),
                presenceService.lastSeen(1L));
    }

    @Test
    void online_withinWindow_offlineAfterWindow() {
        presenceService.heartbeat(1L);

        clock.advance(Duration.ofSeconds(89));
        assertTrue(presenceService.isOnline(1L));

        clock.advance(Duration.ofSeconds(2)); // 91s since heartbeat
        assertFalse(presenceService.isOnline(1L));
    }

    @Test
    void unknownUser_isNotOnline() {
        assertNull(presenceService.lastSeen(99L));
        assertFalse(presenceService.isOnline(99L));
        assertTrue(presenceService.onlineUserIds().isEmpty());
    }

    @Test
    void nullUserId_isIgnored() {
        presenceService.heartbeat(null);

        assertNull(presenceService.lastSeen(null));
        assertFalse(presenceService.isOnline(null));
        assertTrue(presenceService.onlineUserIds().isEmpty());
    }

    @Test
    void onlineUserIds_onlyIncludesUsersWithinWindow() {
        presenceService.heartbeat(1L);
        clock.advance(Duration.ofSeconds(100)); // user 1 now offline
        presenceService.heartbeat(2L);

        assertEquals(java.util.Set.of(2L), presenceService.onlineUserIds());
    }

    @Test
    void listOnlineUsers_resolvesDetailsSortedByName() {
        AppUser sita = user(2L, "sita", "Sita Devi", Role.USER);
        AppUser ram = user(1L, "ram", "Ram Kumar", Role.HELPER);
        presenceService.heartbeat(1L);
        presenceService.heartbeat(2L);
        clock.advance(Duration.ofSeconds(30));
        when(userRepository.findAllById(any())).thenReturn(List.of(sita, ram));

        List<OnlineUserResponse> online = presenceService.listOnlineUsers();

        assertEquals(2, online.size());
        assertEquals("Ram Kumar", online.get(0).displayName());
        assertEquals("ram", online.get(0).loginId());
        assertEquals("HELPER", online.get(0).role());
        assertEquals(Instant.parse("2026-12-04T12:00:00Z"),
                online.get(0).lastSeenAt());
        assertEquals(30, online.get(0).secondsAgo());
        assertEquals("Sita Devi", online.get(1).displayName());
    }

    @Test
    void listOnlineUsers_skipsDisabledAndMissingUsers() {
        AppUser disabled = user(3L, "gone", "Gone User", Role.USER);
        disabled.setEnabled(false);
        presenceService.heartbeat(3L);
        presenceService.heartbeat(4L); // id 4 has no account any more
        when(userRepository.findAllById(any())).thenReturn(List.of(disabled));

        assertTrue(presenceService.listOnlineUsers().isEmpty());
    }

    @Test
    void listOnlineUsers_nobodyOnline_returnsEmpty() {
        assertTrue(presenceService.listOnlineUsers().isEmpty());
    }
}
