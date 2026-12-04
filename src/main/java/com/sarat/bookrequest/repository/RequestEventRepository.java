package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.RequestEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RequestEventRepository extends JpaRepository<RequestEvent, Long> {

    List<RequestEvent> findByRequestIdOrderByCreatedAtDesc(Long requestId);

    List<RequestEvent> findByRequestIdInOrderByCreatedAtDesc(java.util.List<Long> requestIds);

    /** Global activity feed: newest events across all requests. */
    List<RequestEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
