package ma.eventnear.controller;

import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.notification.NotificationResponse;
import ma.eventnear.service.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public List<NotificationResponse> list(Authentication auth) {
        return notificationService.listMyNotifications(auth.getName());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(Authentication auth) {
        return Map.of("unreadCount", notificationService.countUnread(auth.getName()));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markAsRead(Authentication auth, @PathVariable Long notificationId) {
        return notificationService.markAsRead(auth.getName(), notificationId);
    }

    @PatchMapping("/read-all")
    public Map<String, Integer> markAllAsRead(Authentication auth) {
        return Map.of("updated", notificationService.markAllAsRead(auth.getName()));
    }
}
