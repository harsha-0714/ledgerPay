package com.ledgerpay.integration;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.common.ApiException;
import com.ledgerpay.ledger.AuditReport;
import com.ledgerpay.ledger.LedgerAuditService;
import com.ledgerpay.support.AbstractMySqlTest;
import com.ledgerpay.support.Actor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The same correctness contract must hold for every locking strategy; subclasses pick the strategy. */
abstract class AbstractTransferConcurrencyTest extends AbstractMySqlTest {

    @Autowired LedgerAuditService audit;

    @Test
    void randomTransfersConserveMoneyAndNeverOverdraw() throws Exception {
        List<Actor> actors = IntStream.range(0, 8).mapToObj(i -> newActor(50_000)).toList();
        long before = actors.stream().mapToLong(this::balance).sum();

        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            futures.add(pool.submit(() -> {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                int a = rnd.nextInt(actors.size());
                int b = (a + 1 + rnd.nextInt(actors.size() - 1)) % actors.size();   // b != a; opposing pairs happen often
                transfers.transfer(actors.get(a).userId(), key(), cmd(actors.get(a), actors.get(b), 1 + rnd.nextInt(5_000)));
                return null;
            }));
        }
        for (Future<?> f : futures) f.get(60, TimeUnit.SECONDS);   // any unexpected exception fails the test
        pool.shutdown();

        assertEquals(before, actors.stream().mapToLong(this::balance).sum(), "money was created or destroyed");
        actors.forEach(a -> assertTrue(balance(a) >= 0, "overdrawn account"));
        AuditReport report = audit.verify();
        assertTrue(report.ok(), () -> "audit failed: " + report.violations());
    }

    @Test
    void hotAccountCannotBeDoubleSpent() throws Exception {
        Actor hot = newActor(5_000);
        Actor sink = newActor(0);

        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < 100; i++) {          // 100 x 100 asked, only 5_000 available
            futures.add(pool.submit(() -> {
                try {
                    transfers.transfer(hot.userId(), key(), cmd(hot, sink, 100));
                    return true;
                } catch (ApiException e) {
                    if ("INSUFFICIENT_FUNDS".equals(e.code())) return false;
                    throw e;
                }
            }));
        }
        long succeeded = 0;
        for (Future<Boolean> f : futures) if (f.get(60, TimeUnit.SECONDS)) succeeded++;
        pool.shutdown();

        assertEquals(50, succeeded);
        assertEquals(0, balance(hot));
        assertEquals(5_000, balance(sink));
        assertTrue(audit.verify().ok());
    }
}
