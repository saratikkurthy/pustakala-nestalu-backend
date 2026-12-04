package com.sarat.bookrequest.service;

import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

/**
 * Admin announcement: one email to every enabled regular user
 * (admins are not recipients). Duplicate addresses are emailed once.
 */
@Service
public class AnnouncementService {

    private final AppUserRepository userRepository;
    private final EmailService emailService;

    public AnnouncementService(AppUserRepository userRepository, EmailService emailService) {
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    /**
     * Sends the announcement and returns how many distinct email
     * addresses it was sent to.
     */
    public int sendAnnouncement(String subject, String body) {
        if (subject == null || subject.isBlank()) {
            throw new BadRequestException("Announcement subject is required.");
        }
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Announcement message is required.");
        }
        Set<String> seen = new HashSet<>();
        int sent = 0;
        for (AppUser user : userRepository.findByRoleAndEnabledTrue(Role.USER)) {
            String email = user.getEmail();
            if (email == null || email.isBlank()) {
                continue;
            }
            if (!seen.add(email.trim().toLowerCase())) {
                continue;
            }
            emailService.sendEmail(email.trim(), subject.trim(), body.trim());
            sent++;
        }
        return sent;
    }
}
