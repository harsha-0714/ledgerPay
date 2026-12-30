package com.ledgerpay.notification;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByUserIdAndEventId(Long userId, String eventId);

    List<Notification> findTop50ByUserIdOrderByIdDesc(Long userId);
}
