package com.ledgerpay.support;

import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.auth.AuthDtos.AuthResponse;
import com.ledgerpay.auth.AuthDtos.RegisterRequest;
import com.ledgerpay.transfer.TransferCommand;
import com.ledgerpay.transfer.TransferService;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import com.ledgerpay.auth.AuthService;

/**
 * One real MySQL 8.4 for the whole test JVM (started once, reused by every Spring context).
 * Concurrency bugs are database-behaviour bugs: H2 would happily pass tests that production fails.
 * Needs Docker. Skip with: mvn test -Dgroups='!integration'
 */
@Tag("integration")
@SpringBootTest
public abstract class AbstractMySqlTest {

    // root so the migration can create triggers regardless of binlog settings
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ledgerpay").withUsername("root").withPassword("test");

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> MYSQL.getJdbcUrl() + "?serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false");
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "20");
        r.add("spring.datasource.hikari.minimum-idle", () -> "2");
        r.add("ledgerpay.jwt.secret", () -> "test-secret-test-secret-test-secret-123456");
        r.add("ledgerpay.scheduling.enabled", () -> "false");   // tests drive the jobs by hand
    }

    @Autowired protected AuthService auth;
    @Autowired protected TransferService transfers;
    @Autowired protected AccountRepository accountRepo;

    protected Actor newActor(long fundedMinor) {
        AuthResponse r = auth.register(new RegisterRequest(UUID.randomUUID() + "@test.dev", "password123", "Test User"));
        if (fundedMinor > 0) {
            transfers.deposit(r.userId(), r.accountId(), UUID.randomUUID().toString(), fundedMinor);
        }
        return new Actor(r.userId(), r.accountId());
    }

    protected long balance(Actor a) {
        return accountRepo.findById(a.accountId()).orElseThrow().getBalance();
    }

    protected static TransferCommand cmd(Actor from, Actor to, long amount) {
        return new TransferCommand(from.accountId(), to.accountId(), amount, null, "transfer");
    }

    protected static String key() {
        return UUID.randomUUID().toString();
    }
}
