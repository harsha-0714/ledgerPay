package com.ledgerpay.account;

import com.ledgerpay.common.ApiException;
import com.ledgerpay.ledger.LedgerEntry;
import com.ledgerpay.ledger.LedgerEntryRepository;
import com.ledgerpay.security.AuthPrincipal;
import com.ledgerpay.transfer.IdempotencyHeaders;
import com.ledgerpay.transfer.IdempotentResult;
import com.ledgerpay.transfer.TransferDtos.DepositRequest;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import com.ledgerpay.transfer.TransferService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts/me")
public class AccountController {
    public record AccountResponse(long id, long balance, String currency) {}

    public record LedgerEntryView(long seq, String direction, long amount, long balanceAfter, long transferId,
                                  String prevHash, String hash, long createdAtMs) {
        static LedgerEntryView of(LedgerEntry e) {
            return new LedgerEntryView(e.getSeq(), e.getDirection().name(), e.getAmount(), e.getBalanceAfter(),
                    e.getTransferId(), e.getPrevHash(), e.getHash(), e.getCreatedAtMs());
        }
    }

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;
    private final TransferService transfers;

    public AccountController(AccountRepository accounts, LedgerEntryRepository ledger, TransferService transfers) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.transfers = transfers;
    }

    @GetMapping
    public AccountResponse me(@AuthenticationPrincipal AuthPrincipal me) {
        Account a = mine(me);
        return new AccountResponse(a.getId(), a.getBalance(), a.getCurrency());
    }

    /** Simulated top-up funded by the treasury account. Same idempotency rules as a transfer. */
    @PostMapping("/deposit")
    public ResponseEntity<TransferResponse> deposit(@AuthenticationPrincipal AuthPrincipal me,
                                                    @RequestHeader("Idempotency-Key") String key,
                                                    @Valid @RequestBody DepositRequest req) {
        IdempotencyHeaders.validate(key);
        Account a = mine(me);
        IdempotentResult<TransferResponse> r = transfers.deposit(me.userId(), a.getId(), key, req.amount());
        return IdempotencyHeaders.respond(r);
    }

    @GetMapping("/ledger")
    public List<LedgerEntryView> ledger(@AuthenticationPrincipal AuthPrincipal me,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        Account a = mine(me);
        return ledger.findByAccountIdOrderBySeqDesc(a.getId(), PageRequest.of(Math.max(page, 0), clamp(size)))
                .stream().map(LedgerEntryView::of).toList();
    }

    private Account mine(AuthPrincipal me) {
        return accounts.findByUserId(me.userId())
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account not found"));
    }

    static int clamp(int size) { return Math.min(Math.max(size, 1), 100); }
}
