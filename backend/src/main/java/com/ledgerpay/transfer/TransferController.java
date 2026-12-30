package com.ledgerpay.transfer;

import com.ledgerpay.account.Account;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.common.ApiException;
import com.ledgerpay.security.AuthPrincipal;
import com.ledgerpay.transfer.TransferDtos.TransferRequest;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {
    private final TransferService service;
    private final AccountRepository accounts;
    private final TransferRepository transfers;

    public TransferController(TransferService service, AccountRepository accounts, TransferRepository transfers) {
        this.service = service;
        this.accounts = accounts;
        this.transfers = transfers;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> create(@AuthenticationPrincipal AuthPrincipal me,
                                                   @RequestHeader("Idempotency-Key") String key,
                                                   @Valid @RequestBody TransferRequest req) {
        IdempotencyHeaders.validate(key);
        // The source account is derived from the token, never from the request body: no way to move
        // money out of somebody else's account (no BOLA / IDOR).
        Account mine = accounts.findByUserId(me.userId())
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account not found"));
        TransferCommand cmd = new TransferCommand(mine.getId(), req.toAccountId(), req.amount(),
                blankToNull(req.reference()), "transfer");
        return IdempotencyHeaders.respond(service.transfer(me.userId(), key, cmd));
    }

    @GetMapping
    public List<TransferResponse> list(@AuthenticationPrincipal AuthPrincipal me,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        Account mine = accounts.findByUserId(me.userId())
                .orElseThrow(() -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account not found"));
        int s = Math.min(Math.max(size, 1), 100);
        return transfers.findByFromAccountIdOrToAccountIdOrderByIdDesc(mine.getId(), mine.getId(),
                PageRequest.of(Math.max(page, 0), s)).stream().map(TransferResponse::from).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
