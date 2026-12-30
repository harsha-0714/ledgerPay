package com.ledgerpay.webhook;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookSubscriptionRepository extends JpaRepository<WebhookSubscription, Long> {
    List<WebhookSubscription> findByUserIdOrderByIdDesc(Long userId);

    List<WebhookSubscription> findByUserIdAndActiveTrue(Long userId);

    long countByUserId(Long userId);
}
