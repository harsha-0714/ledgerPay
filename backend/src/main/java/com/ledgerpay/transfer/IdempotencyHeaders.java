package com.ledgerpay.transfer;

import com.ledgerpay.common.ApiException;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;

public final class IdempotencyHeaders {
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_.:-]{8,128}");

    private IdempotencyHeaders() {}

    public static void validate(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw ApiException.badRequest("INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 8-128 characters: letters, digits, '_', '.', ':' or '-'");
        }
    }

    /** 201 for a fresh execution, 200 for a replay of a stored response. */
    public static ResponseEntity<TransferResponse> respond(IdempotentResult<TransferResponse> r) {
        return ResponseEntity.status(r.replayed() ? 200 : 201)
                .header("Idempotent-Replayed", String.valueOf(r.replayed()))
                .body(r.value());
    }
}
