package ma.ewallet.account.api;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.InsufficientFundsException;
import ma.ewallet.account.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @Test
    void openAccountReturns201WithLocation() throws Exception {
        Account account = Account.open("user-1", "Oussama Sina", "MAD", "EW00000000000001");
        when(accountService.open("user-1", "Oussama Sina", null)).thenReturn(account);

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ownerId": "user-1", "ownerName": "Oussama Sina"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/accounts/" + account.getId())))
                .andExpect(jsonPath("$.accountNumber").value("EW00000000000001"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void openAccountWithMissingFieldsReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ownerId": "", "currency": "dirham"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.ownerId").exists())
                .andExpect(jsonPath("$.errors.ownerName").exists())
                .andExpect(jsonPath("$.errors.currency").exists());
    }

    @Test
    void malformedJsonReturnsProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void listWithoutOwnerIdReturnsProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(id)).thenThrow(new AccountNotFoundException(id));

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Account not found"));
    }

    @Test
    void negativeDepositReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": -10}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void insufficientFundsMapsTo422() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.deposit(eq(id), any(BigDecimal.class)))
                .thenThrow(new InsufficientFundsException(id, BigDecimal.ZERO, BigDecimal.TEN));

        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Insufficient funds"));
    }
}
