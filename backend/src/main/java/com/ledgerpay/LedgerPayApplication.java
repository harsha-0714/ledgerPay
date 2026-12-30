package com.ledgerpay;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LedgerPayApplication {
    public static void main(String[] args) {
        SpringApplication.run(LedgerPayApplication.class, args);
    }
}
