package com.ledgerpay.integration;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.common.ApiException;
import com.ledgerpay.support.AbstractMySqlTest;
import com.ledgerpay.support.Actor;
import com.ledgerpay.transfer.IdempotentResult;
import com.ledgerpay.transfer.TransferCommand;
import com.ledgerpay.transfer.TransferDtos.TransferResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@Tag("integration")
@SpringBootTest(properties = {"ledgerpay.transfer.strategy=pessimistic", "ledgerpay.transfer.max-attempts=50"})
class IdempotencyTest extends AbstractMySqlTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void sameKeyTwiceReturnsSameTransferAndDebitsOnce() {
        Actor a = newActor(10_000), b = newActor(0);
        String k = key();

        IdempotentResult<TransferResponse> first = transfers.transfer(a.userId(), k, cmd(a, b, 2_500));
        IdempotentResult<TransferResponse> second = transfers.transfer(a.userId(), k, cmd(a, b, 2_500));

        assertFalse(first.replayed());
        assertTrue(second.replayed());
        assertEquals(first.value().id(), second.value().id());
        assertEquals(7_500, balance(a));
        assertEquals(2_500, balance(b));
    }

    @Test
    void sameKeyDifferentPayloadIsRejected() {
        Actor a = newActor(10_000), b = newActor(0);
        String k = key();
        transfers.transfer(a.userId(), k, cmd(a, b, 1_000));

        ApiException e = assertThrows(ApiException.class, () -> transfers.transfer(a.userId(), k, cmd(a, b, 9_999)));
        assertEquals("IDEMPOTENCY_KEY_REUSED", e.code());
        assertEquals(9_000, balance(a));
    }

    @Test
    void concurrentDuplicatesExecuteExactlyOnce() throws Exception {
        Actor a = newActor(10_000), b = newActor(0);
        String k = key();
        int n = 12;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    return transfers.transfer(a.userId(), k, cmd(a, b, 1_000)).replayed() ? "replayed" : "executed";
                } catch (ApiException e) {
                    return e.code();
                }
            }));
        }
        start.countDown();
        List<String> results = new ArrayList<>();
        for (Future<String> f : futures) results.add(f.get(30, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(1, results.stream().filter("executed"::equals).count(), results.toString());
        results.forEach(r -> assertTrue(Set.of("executed", "replayed", "REQUEST_IN_PROGRESS").contains(r), r));
        assertEquals(9_000, balance(a));
        assertEquals(1_000, balance(b));
    }

    @Test
    void failedRequestReleasesItsKey() {
        Actor a = newActor(100), b = newActor(0);
        String k = key();

        ApiException e = assertThrows(ApiException.class, () -> transfers.transfer(a.userId(), k, cmd(a, b, 500)));
        assertEquals("INSUFFICIENT_FUNDS", e.code());

        transfers.deposit(a.userId(), a.accountId(), key(), 1_000);
        IdempotentResult<TransferResponse> retry = transfers.transfer(a.userId(), k, cmd(a, b, 500));
        assertFalse(retry.replayed());
        assertEquals(600, balance(a));
    }

    @Test
    void rejectedTransferLeavesNoTraceInOutbox() {
        Actor a = newActor(100), b = newActor(0);
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events", Long.class);

        assertThrows(ApiException.class, () -> transfers.transfer(a.userId(), key(), cmd(a, b, 500)));

        long after = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events", Long.class);
        assertEquals(before, after, "event leaked from a rolled-back transaction");
    }

    @Test
    void cannotTransferToUnknownAccount() {
        Actor a = newActor(100);
        TransferCommand bad = new TransferCommand(a.accountId(), 9_999_999L, 10, null, "transfer");
        ApiException e = assertThrows(ApiException.class, () -> transfers.transfer(a.userId(), key(), bad));
        assertEquals("ACCOUNT_NOT_FOUND", e.code());
    }
}
