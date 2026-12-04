package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.RequestNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RequestNoteRepository extends JpaRepository<RequestNote, Long> {

    List<RequestNote> findByRequestIdOrderByCreatedAtDesc(Long requestId);

    long countByRequestId(Long requestId);

    List<RequestNote> findByRequestIdIn(List<Long> requestIds);

    /** Notes whose text contains the query (case-insensitive) — backs
     *  the admin "search inside notes" lookup. */
    List<RequestNote> findByTextContainingIgnoreCase(String text);
}
