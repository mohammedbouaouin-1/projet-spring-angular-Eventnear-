package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Notification;
import ma.eventnear.domain.entity.User;
import ma.eventnear.dto.notification.NotificationResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final ServiceSupport serviceSupport;

    @Transactional
    public void notify(User recipient, String type, String title, String message, String refType, Long refId) {
        notificationRepository.save(Notification.builder()
                .user(recipient)
                .type(type)
                .title(title)
                .message(message)
                .referenceType(refType)
                .referenceId(refId)
                .isRead(false)
                .build());
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listMyNotifications(String email) {
        User user = serviceSupport.requireUser(email);
        List<NotificationResponse> responses = new ArrayList<>();
        for (Notification notification : notificationRepository.findTop30ByUserIdOrderByCreatedAtDesc(user.getId())) {
            responses.add(NotificationResponse.from(notification));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public long countUnread(String email) {
        User user = serviceSupport.requireUser(email);
        return notificationRepository.countByUserIdAndIsReadFalse(user.getId());
    }

    @Transactional
    public NotificationResponse markAsRead(String email, Long notificationId) {
        User user = serviceSupport.requireUser(email);
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification introuvable"));
        notification.setIsRead(true);
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllAsRead(String email) {
        User user = serviceSupport.requireUser(email);
        return notificationRepository.markAllAsReadByUserId(user.getId());
    }
}
