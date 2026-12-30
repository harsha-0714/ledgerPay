package com.ledgerpay.ledger;

import java.time.Instant;
import java.util.List;

public record AuditReport(boolean ok, Instant checkedAt, long accountsChecked, long entriesChecked,
                          List<String> violations) {}
