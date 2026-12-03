package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookRequestRepository extends JpaRepository<BookRequest, Long> {

    long countByStatus(RequestStatus status);

    /** Most recently created requests (dashboard "recent" list). */
    List<BookRequest> findTop8ByOrderByCreatedAtDesc();

    /** Completed requests whose delivered pages were never filled in. */
    List<BookRequest> findByStatusAndPagesDelivered(RequestStatus status, int pagesDelivered);

    /** Admin work queue: oldest first (by request date, so backfilled
     *  entries with original dates slot into chronological order). */
    List<BookRequest> findAllByOrderByRequestDateAscCreatedAtAsc();

    /** Admin work queue with priority requests pinned first. */
    List<BookRequest> findAllByOrderByPriorityDescRequestDateAscCreatedAtAsc();

    /** Duplicate check: same user + same title (case-insensitive). */
    List<BookRequest> findByUserIdAndBookTitleIgnoreCase(Long userId, String bookTitle);

    /** A user's own requests: newest first. */
    List<BookRequest> findByUserIdOrderByCreatedAtDesc(Long userId);
}
