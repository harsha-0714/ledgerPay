package com.ledgerpay.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.ledgerpay.webhook.UrlValidator;
import org.junit.jupiter.api.Test;

class UrlValidatorTest {
    @Test
    void blocksInternalAddresses() {
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("https://127.0.0.1/hook", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("https://10.1.2.3/hook", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("https://192.168.0.5/hook", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("https://169.254.169.254/latest/meta-data", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("https://[::1]/hook", false));
    }

    @Test
    void blocksNonHttpsAndOtherSchemes() {
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("http://8.8.8.8/hook", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("ftp://8.8.8.8/hook", false));
        assertThrows(IllegalArgumentException.class, () -> UrlValidator.validate("not a url", false));
    }

    @Test
    void allowsPublicHttpsAndLocalWhenExplicitlyEnabled() {
        assertDoesNotThrow(() -> UrlValidator.validate("https://8.8.8.8/hook", false));
        assertDoesNotThrow(() -> UrlValidator.validate("http://localhost:9000/hook", true));
    }
}
