package ma.ewallet.notification.api;

import ma.ewallet.notification.domain.Notification;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** The caller's 50 most recent notifications, newest first. */
    @GetMapping
    public List<NotificationResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return notificationService.listForUser(jwt.getSubject()).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    public record NotificationResponse(
            UUID id,
            UUID accountId,
            UUID transferId,
            NotificationType type,
            String message,
            Instant createdAt) {

        static NotificationResponse from(Notification notification) {
            return new NotificationResponse(notification.getId(), notification.getAccountId(),
                    notification.getTransferId(), notification.getType(), notification.getMessage(),
                    notification.getCreatedAt());
        }
    }
}
