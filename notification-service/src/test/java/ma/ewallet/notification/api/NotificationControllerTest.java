package ma.ewallet.notification.api;

import ma.ewallet.notification.domain.Notification;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationService notificationService;

    @Test
    void listsTheNotificationsOfAnAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(notificationService.listForAccount(accountId)).thenReturn(List.of(
                new Notification(accountId, UUID.randomUUID(), NotificationType.TRANSFER_RECEIVED, "You received 5.00 MAD")));

        mockMvc.perform(get("/api/v1/notifications").param("accountId", accountId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("TRANSFER_RECEIVED"))
                .andExpect(jsonPath("$[0].message").value("You received 5.00 MAD"));
    }

    @Test
    void invalidAccountIdReturnsProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/notifications").param("accountId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
