package ma.ewallet.notification.api;

import ma.ewallet.notification.domain.Notification;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.security.SecurityConfig;
import ma.ewallet.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationService notificationService;

    @Test
    void listsTheCallersNotifications() throws Exception {
        when(notificationService.listForUser("user-1")).thenReturn(List.of(new Notification(
                "user-1", UUID.randomUUID(), UUID.randomUUID(), NotificationType.TRANSFER_RECEIVED,
                "You received 5.00 MAD")));

        mockMvc.perform(get("/api/v1/notifications")
                        .with(jwt().jwt(token -> token.subject("user-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_user"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("TRANSFER_RECEIVED"))
                .andExpect(jsonPath("$[0].message").value("You received 5.00 MAD"));
    }

    @Test
    void requestWithoutTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());
    }
}
