package com.gonggugonggu.notification.repository;

import com.gonggugonggu.notification.domain.OperatorNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OperatorNotificationRepository extends JpaRepository<OperatorNotification, Long> {
    Page<OperatorNotification> findByRecipientEmail(String email, Pageable pageable);

    Optional<OperatorNotification> findByIdAndRecipientEmail(Long id, String email);

    long countByRecipientEmailAndReadAtIsNull(String email);

    boolean existsByEventKey(String eventKey);
}
