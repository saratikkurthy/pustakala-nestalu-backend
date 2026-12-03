package com.sarat.bookrequest.config;

import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * One-time data fix (idempotent, runs at every startup): completed
 * requests created before the pages auto-fill existed can have
 * pagesDelivered = 0. A completed book counts as fully delivered, so
 * fill pagesDelivered from pagesRequested for those rows.
 */
@Component
public class CompletedPagesDataFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CompletedPagesDataFix.class);

    private final BookRequestRepository requestRepository;

    public CompletedPagesDataFix(BookRequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        List<BookRequest> stale = requestRepository
                .findByStatusAndPagesDelivered(RequestStatus.COMPLETED, 0);
        int fixed = 0;
        for (BookRequest request : stale) {
            if (request.getPagesRequested() != null && request.getPagesRequested() > 0) {
                request.setPagesDelivered(request.getPagesRequested());
                requestRepository.save(request);
                fixed++;
            }
        }
        if (fixed > 0) {
            log.info("Completed-pages data fix: filled pagesDelivered for {} completed request(s).", fixed);
        }
    }
}
