package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.AdminNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {

    List<AdminNotification> findTop50ByOrderByCreatedAtDesc();

    long countByReadFlagFalse();

    List<AdminNotification> findByReadFlagFalse();
}
