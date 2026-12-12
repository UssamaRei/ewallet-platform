package ma.ewallet.account.api;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountAccessDeniedException;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.InsufficientFundsException;
import ma.ewallet.account.security.CurrentUser;
import ma.ewallet.account.security.SecurityConfig;
import ma.ewallet.account.service.AccountService;
import ma.ewallet.account.service.TransferPostingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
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

@WebMvcTest({AccountController.class, TransferPostingController.class})
@Import(SecurityConfig.class)
class AccountControllerTest {

    private static final String USER_ID = "user-1";
    private static final CurrentUser OUSSAMA = new CurrentUser(USER_ID, "Oussama Sina", false);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @MockBean
    private TransferPostingService postingService;

    @Test
    void requestWithoutTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void openAccountUsesTheTokenAsOwnerAndReturns201() throws Exception {
        Account account = Account.open(USER_ID, "Oussama Sina", "MAD", "EW00000000000001");
        when(accountService.open(OUSSAMA, null)).thenReturn(account);

        mockMvc.perform(post("/api/v1/accounts").with(user()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/accounts/" + account.getId())))
                .andExpect(jsonPath("$.ownerId").value(USER_ID))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void invalidCurrencyReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currency": "dirham"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currency").exists());
    }

    @Test
    void listReturnsTheCallersAccounts() throws Exception {
        when(accountService.listByOwner(USER_ID))
                .thenReturn(List.of(Account.open(USER_ID, "Oussama Sina", "MAD", "EW00000000000001")));

        mockMvc.perform(get("/api/v1/accounts").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ownerId").value(USER_ID));
    }

    @Test
    void listingSomeoneElsesAccountsNeedsAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/accounts").param("ownerId", "someone-else").with(user()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/accounts").param("ownerId", "someone-else").with(admin()))
                .andExpect(status().isOk());
    }

    @Test
    void accountOfAnotherUserReturns403() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(OUSSAMA, id)).thenThrow(new AccountAccessDeniedException(id));

        mockMvc.perform(get("/api/v1/accounts/{id}", id).with(user()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Access denied"));
    }

    @Test
    void onlyAdminsCanReactivateAnAccount() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.activate(id)).thenReturn(Account.open(USER_ID, "Oussama Sina", "MAD", "EW1"));

        mockMvc.perform(post("/api/v1/accounts/{id}/activate", id).with(user()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/accounts/{id}/activate", id).with(admin()))
                .andExpect(status().isOk());
    }

    @Test
    void internalApiRejectsUserTokens() throws Exception {
        mockMvc.perform(post("/internal/v1/transfer-postings").with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalApiAcceptsTheTransferServiceToken() throws Exception {
        UUID transferId = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        when(postingService.post(eq(transferId), eq(USER_ID), eq(source), eq(target), any()))
                .thenReturn(new TransferPostingService.PostedTransfer(transferId, "MAD", USER_ID, "user-2"));

        mockMvc.perform(post("/internal/v1/transfer-postings")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_transfer-poster")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transferId": "%s", "initiatedBy": "%s", "sourceAccountId": "%s",
                                 "targetAccountId": "%s", "amount": 10.00}
                                """.formatted(transferId, USER_ID, source, target)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetOwnerId").value("user-2"));
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(OUSSAMA, id)).thenThrow(new AccountNotFoundException(id));

        mockMvc.perform(get("/api/v1/accounts/{id}", id).with(user()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Account not found"));
    }

    @Test
    void negativeDepositReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", UUID.randomUUID()).with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": -10}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonReturnsProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", UUID.randomUUID()).with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void insufficientFundsMapsTo422() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.deposit(eq(OUSSAMA), eq(id), any(BigDecimal.class)))
                .thenThrow(new InsufficientFundsException(id, BigDecimal.ZERO, BigDecimal.TEN));

        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", id).with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Insufficient funds"));
    }

    /** A token like Keycloak's for a normal user. */
    private static RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(USER_ID).claim("name", "Oussama Sina"))
                .authorities(new SimpleGrantedAuthority("ROLE_user"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("admin-1").claim("name", "Back Office")
                        .claim("realm_access", java.util.Map.of("roles", List.of("user", "admin"))))
                .authorities(new SimpleGrantedAuthority("ROLE_user"), new SimpleGrantedAuthority("ROLE_admin"));
    }
}
