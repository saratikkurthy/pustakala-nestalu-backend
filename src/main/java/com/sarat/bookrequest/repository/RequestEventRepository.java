package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.RequestEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface RequestEventRepository extends JpaRepository<RequestEvent, Long> {

    List<RequestEvent> findByRequestIdOrderByCreatedAtDesc(Long requestId);

    List<RequestEvent> findByRequestIdInOrderByCreatedAtDesc(java.util.List<Long> requestIds);

    /** Global activity feed: newest events across all requests. */
    List<RequestEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** Events of one type in a time window [from, to) — used for the
     *  daily pages-delivered total (PAGES_UPDATED events of today). */
    List<RequestEvent> findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            String eventType, LocalDateTime from, LocalDateTime to);

    /** Events of one type in a time window [from, to), oldest first —
     *  used for the activity heatmap and the weekly KPI trends. */
    List<RequestEvent> findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
            String eventType, LocalDateTime from, LocalDateTime to);

    /** All events of one type, oldest first — used for the phase
     *  bottleneck stats (STATUS_CHANGED history). */
    List<RequestEvent> findByEventTypeOrderByCreatedAtAsc(String eventType);
}
