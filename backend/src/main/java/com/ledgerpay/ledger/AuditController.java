package com.ledgerpay.ledger;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Demo scope: any signed-in user may run it. In production, restrict to an operator role. */
@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final LedgerAuditService audit;

    public AuditController(LedgerAuditService audit) {
        this.audit = audit;
    }

    @GetMapping("/verify")
    public AuditReport verify() {
        return audit.verify();
    }
}
