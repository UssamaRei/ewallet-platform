package ma.ewallet.transfer.api;

import ma.ewallet.transfer.domain.IdempotencyKeyConflictException;
import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferNotFoundException;
import ma.ewallet.transfer.security.CurrentUser;
import ma.ewallet.transfer.security.SecurityConfig;
import ma.ewallet.transfer.service.TransferResult;
import ma.ewallet.transfer.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransferController.class)
@Import(SecurityConfig.class)
class TransferControllerTest {

    private static final String USER_ID = "user-1";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TransferService transferService;

    private final UUID source = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();

    @Test
    void requestWithoutTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/transfers"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void newTransferIsMadeForTheLoggedInUserAndReturns201() throws Exception {
        Transfer transfer = completedTransfer();
        when(transferService.create(eq(USER_ID), eq("key-1"), eq(source), eq(target), any()))
                .thenReturn(new TransferResult(transfer, true));

        mockMvc.perform(transferRequest("key-1"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/transfers/" + transfer.getId())))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void replayedTransferReturns200() throws Exception {
        when(transferService.create(eq(USER_ID), eq("key-1"), eq(source), eq(target), any()))
                .thenReturn(new TransferResult(completedTransfer(), false));

        mockMvc.perform(transferRequest("key-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void missingIdempotencyKeyReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/transfers").with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("10.00")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/transfers").with(user())
                        .header(TransferController.IDEMPOTENCY_KEY_HEADER, "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId": "%s", "amount": -5}
                                """.formatted(source)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.targetAccountId").exists())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void reusedKeyReturns422() throws Exception {
        when(transferService.create(eq(USER_ID), eq("key-1"), eq(source), eq(target), any()))
                .thenThrow(new IdempotencyKeyConflictException("key-1"));

        mockMvc.perform(transferRequest("key-1"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Idempotency key reused"));
    }

    @Test
    void listReturnsTheCallersTransfers() throws Exception {
        when(transferService.listForUser(USER_ID)).thenReturn(List.of(completedTransfer()));

        mockMvc.perform(get("/api/v1/transfers").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void someoneElsesTransferLooksNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(transferService.get(new CurrentUser(USER_ID, false), id)).thenThrow(new TransferNotFoundException(id));

        mockMvc.perform(get("/api/v1/transfers/{id}", id).with(user()))
                .andExpect(status().isNotFound());
    }

    private static RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(USER_ID)).authorities(new SimpleGrantedAuthority("ROLE_user"));
    }

    private MockHttpServletRequestBuilder transferRequest(String idempotencyKey) {
        return post("/api/v1/transfers").with(user())
                .header(TransferController.IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("10.00"));
    }

    private String body(String amount) {
        return """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": %s}
                """.formatted(source, target, amount);
    }

    private Transfer completedTransfer() {
        Transfer transfer = Transfer.request(USER_ID, "key-1", source, target, new BigDecimal("10.00"));
        transfer.complete("MAD", "user-2");
        return transfer;
    }
}
