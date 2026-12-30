package com.ledgerpay.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
public class CoreConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Tests switch this off so background jobs never race with assertions. */
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "ledgerpay.scheduling.enabled", havingValue = "true", matchIfMissing = true)
    static class SchedulingConfig {}
}
