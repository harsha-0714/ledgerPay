package com.ledgerpay.integration;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;

@Tag("integration")
@SpringBootTest(properties = {"ledgerpay.transfer.strategy=pessimistic", "ledgerpay.transfer.max-attempts=50"})
class PessimisticConcurrencyTest extends AbstractTransferConcurrencyTest {}
