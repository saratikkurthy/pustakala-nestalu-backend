package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class BookRequestService {

    private final BookRequestRepository requestRepository;

    public BookRequestService(BookRequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    @Transactional
    public BookRequestResponse createRequest(AppUser user, CreateBookRequestRequest dto) {
        BookRequest request = new BookRequest(
                user,
                dto.personName(),
                dto.email(),
                dto.bookTitle(),
                dto.pagesRequested(),
                dto.bookLink(),
                dto.notes());
        return BookRequestResponse.from(requestRepository.save(request));
    }

    /** Only the caller's own requests, newest first. */
    @Transactional(readOnly = true)
    public List<BookRequestResponse> myRequests(AppUser user) {
        return requestRepository.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(BookRequestResponse::from)
                .toList();
    }

    /** Admin work queue: every request, oldest first. */
    @Transactional(readOnly = true)
    public List<AdminBookRequestResponse> allRequests() {
        return requestRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(AdminBookRequestResponse::from)
                .toList();
    }

    @Transactional
    public AdminBookRequestResponse updateStatus(Long id, RequestStatus newStatus) {
        BookRequest request = getRequest(id);
        if (newStatus == RequestStatus.COMPLETED) {
            if (request.getStatus() != RequestStatus.COMPLETED) {
                request.setCompletedDate(LocalDateTime.now());
            }
        } else {
            request.setCompletedDate(null);
        }
        request.setStatus(newStatus);
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    @Transactional
    public AdminBookRequestResponse updatePagesDelivered(Long id, int pagesDelivered) {
        BookRequest request = getRequest(id);
        if (pagesDelivered < 0) {
            throw new BadRequestException("pagesDelivered cannot be negative.");
        }
        Integer requested = request.getPagesRequested();
        if (requested != null && pagesDelivered > requested) {
            throw new BadRequestException(
                    "pagesDelivered cannot exceed pagesRequested (" + requested + ").");
        }
        request.setPagesDelivered(pagesDelivered);
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    private BookRequest getRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Book request not found."));
    }
}
