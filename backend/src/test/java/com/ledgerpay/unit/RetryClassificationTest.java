package com.ledgerpay.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.common.ApiException;
import java.lang.reflect.Method;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;

class RetryClassificationTest {

    private static boolean retryable(Throwable t) throws Exception {
        Class<?> c = Class.forName("com.ledgerpay.transfer.TransferService");
        Method m = c.getDeclaredMethod("isRetryable", Throwable.class);
        m.setAccessible(true);
        return (boolean) m.invoke(null, t);
    }

    @Test
    void concurrencyFailuresAreRetried() throws Exception {
        assertTrue(retryable(new DeadlockLoserDataAccessException("deadlock", null)));
        assertTrue(retryable(new CannotAcquireLockException("lock wait timeout")));
        assertTrue(retryable(new OptimisticLockingFailureException("stale version")));
        assertTrue(retryable(new RuntimeException("wrapped", new SQLException("Deadlock found", "40001", 1213))));
    }

    @Test
    void businessErrorsAreNeverRetried() throws Exception {
        assertFalse(retryable(ApiException.unprocessable("INSUFFICIENT_FUNDS", "no")));
        assertFalse(retryable(new IllegalStateException("bug")));
    }
}
