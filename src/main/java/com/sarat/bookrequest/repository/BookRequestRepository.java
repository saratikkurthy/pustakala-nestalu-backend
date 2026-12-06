package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BookRequestRepository extends JpaRepository<BookRequest, Long> {

    long countByStatus(RequestStatus status);

    /** Most recently created requests (dashboard "recent" list). */
    List<BookRequest> findTop8ByOrderByCreatedAtDesc();

    List<BookRequest> findTop8ByDeletedFalseOrderByCreatedAtDesc();

    /** Recycle bin: soft-deleted requests, most recently deleted first. */
    List<BookRequest> findByDeletedTrueOrderByUpdatedAtDesc();

    /** Completed requests whose delivered pages were never filled in. */
    List<BookRequest> findByStatusAndPagesDelivered(RequestStatus status, int pagesDelivered);

    /** Admin work queue with priority requests pinned first, then oldest
     *  first (by request date, so backfilled entries with original dates
     *  slot into chronological order). */
    List<BookRequest> findAllByOrderByPriorityDescRequestDateAscCreatedAtAsc();

    List<BookRequest> findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc();

    /** Open queue in work order: priority first, then oldest request
     *  date, then lowest id. Used for queue positions and same-book
     *  grouping. */
    List<BookRequest> findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(
            Collection<RequestStatus> statuses);

    /** Duplicate check: same user + same title (case-insensitive). */
    List<BookRequest> findByUserIdAndBookTitleIgnoreCase(Long userId, String bookTitle);

    /** A user's own requests: newest first. */
    List<BookRequest> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<BookRequest> findByUserIdAndDeletedFalseOrderByCreatedAtDesc(Long userId);

    /** Requests merged into the given primary request. */
    List<BookRequest> findByMergedIntoId(Long mergedIntoId);

    /** Requests in one status (e.g. COMPLETED reuse candidates),
     *  most recently completed first. */
    List<BookRequest> findByDeletedFalseAndStatusOrderByCompletedDateDesc(RequestStatus status);
}
