package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.BookRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookRequestRepository extends JpaRepository<BookRequest, Long> {

    /** Admin work queue: oldest first (by request date, so backfilled
     *  entries with original dates slot into chronological order). */
    List<BookRequest> findAllByOrderByRequestDateAscCreatedAtAsc();

    /** A user's own requests: newest first. */
    List<BookRequest> findByUserIdOrderByCreatedAtDesc(Long userId);
}
