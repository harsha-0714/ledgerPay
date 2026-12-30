package com.ledgerpay.notification;

import com.ledgerpay.security.AuthPrincipal;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    public record NotificationView(long id, String type, String message, Instant createdAt) {}

    private final NotificationRepository repo;

    public NotificationController(NotificationRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<NotificationView> list(@AuthenticationPrincipal AuthPrincipal me) {
        return repo.findTop50ByUserIdOrderByIdDesc(me.userId()).stream()
                .map(n -> new NotificationView(n.getId(), n.getType(), n.getMessage(), n.getCreatedAt()))
                .toList();
    }
}
