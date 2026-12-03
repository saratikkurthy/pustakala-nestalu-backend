package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.AdminNotificationResponse;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AdminNotification;
import com.sarat.bookrequest.repository.AdminNotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Admin notification inbox: records user activity (new requests, note
 * replies, edits, cancellations) for the admin to review in-app,
 * complementing the notification emails. Only user actions are
 * recorded — the admin's own actions never notify the admin.
 */
@Service
public class NotificationService {

    public static final String NEW_REQUEST = "NEW_REQUEST";
    public static final String NOTE_REPLY = "NOTE_REPLY";
    public static final String REQUEST_EDITED = "REQUEST_EDITED";
    public static final String REQUEST_CANCELLED = "REQUEST_CANCELLED";

    private final AdminNotificationRepository notificationRepository;

    public NotificationService(AdminNotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /** Record one notification for the admin inbox. */
    @Transactional
    public void notify(String type, String message, Long requestId,
                       String bookTitle, String actorName) {
        notificationRepository.save(new AdminNotification(
                type, message, requestId, bookTitle, actorName));
    }

    /** Newest 50 notifications, newest first. */
    @Transactional(readOnly = true)
    public List<AdminNotificationResponse> list() {
        return notificationRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(AdminNotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notificationRepository.countByReadFlagFalse();
    }

    /** Mark one notification read; returns the updated entry. */
    @Transactional
    public AdminNotificationResponse markRead(Long id) {
        AdminNotification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Notification not found."));
        notification.setReadFlag(true);
        return AdminNotificationResponse.from(notificationRepository.save(notification));
    }

    /** Mark every unread notification read; returns how many changed. */
    @Transactional
    public int markAllRead() {
        List<AdminNotification> unread = notificationRepository.findByReadFlagFalse();
        unread.forEach(n -> n.setReadFlag(true));
        notificationRepository.saveAll(unread);
        return unread.size();
    }
}
