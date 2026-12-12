package ma.ewallet.account.api;

import jakarta.validation.Valid;
import ma.ewallet.account.api.AccountDtos.AccountResponse;
import ma.ewallet.account.api.AccountDtos.MoneyRequest;
import ma.ewallet.account.api.AccountDtos.OpenAccountRequest;
import ma.ewallet.account.domain.Account;
import ma.ewallet.account.security.CurrentUser;
import ma.ewallet.account.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> open(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody(required = false) OpenAccountRequest request) {
        String currency = request == null ? null : request.currency();
        Account account = accountService.open(CurrentUser.from(jwt), currency);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(account.getId())
                .toUri();
        return ResponseEntity.created(location).body(AccountResponse.from(account));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return AccountResponse.from(accountService.get(CurrentUser.from(jwt), id));
    }

    /** The caller's own accounts. Admins may pass {@code ownerId} to see someone else's. */
    @GetMapping
    public List<AccountResponse> list(@AuthenticationPrincipal Jwt jwt,
                                      @RequestParam(required = false) String ownerId) {
        CurrentUser user = CurrentUser.from(jwt);
        if (ownerId != null && !ownerId.equals(user.id()) && !user.admin()) {
            throw new AccessDeniedException("Only an admin can list another user's accounts");
        }
        return accountService.listByOwner(ownerId == null ? user.id() : ownerId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @PostMapping("/{id}/deposits")
    public AccountResponse deposit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                   @Valid @RequestBody MoneyRequest request) {
        return AccountResponse.from(accountService.deposit(CurrentUser.from(jwt), id, request.amount()));
    }

    @PostMapping("/{id}/freeze")
    public AccountResponse freeze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return AccountResponse.from(accountService.freeze(CurrentUser.from(jwt), id));
    }

    @PostMapping("/{id}/activate")
    public AccountResponse activate(@PathVariable UUID id) {
        return AccountResponse.from(accountService.activate(id));
    }
}
