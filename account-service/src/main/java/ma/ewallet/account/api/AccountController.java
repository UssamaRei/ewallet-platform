package ma.ewallet.account.api;

import jakarta.validation.Valid;
import ma.ewallet.account.api.AccountDtos.AccountResponse;
import ma.ewallet.account.api.AccountDtos.MoneyRequest;
import ma.ewallet.account.api.AccountDtos.OpenAccountRequest;
import ma.ewallet.account.domain.Account;
import ma.ewallet.account.service.AccountService;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        Account account = accountService.open(request.ownerId(), request.ownerName(), request.currency());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(account.getId())
                .toUri();
        return ResponseEntity.created(location).body(AccountResponse.from(account));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable UUID id) {
        return AccountResponse.from(accountService.get(id));
    }

    @GetMapping
    public List<AccountResponse> listByOwner(@RequestParam String ownerId) {
        return accountService.listByOwner(ownerId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @PostMapping("/{id}/deposits")
    public AccountResponse deposit(@PathVariable UUID id, @Valid @RequestBody MoneyRequest request) {
        return AccountResponse.from(accountService.deposit(id, request.amount()));
    }

    @PostMapping("/{id}/freeze")
    public AccountResponse freeze(@PathVariable UUID id) {
        return AccountResponse.from(accountService.freeze(id));
    }

    @PostMapping("/{id}/activate")
    public AccountResponse activate(@PathVariable UUID id) {
        return AccountResponse.from(accountService.activate(id));
    }
}
