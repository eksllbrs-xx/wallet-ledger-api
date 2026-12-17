package io.github.eksllbrsxx.ledger.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code ledger.auth.rate-limit.*}: how many sign-up / sign-in requests one IP address may send per window. */
@ConfigurationProperties("ledger.auth.rate-limit")
public record AuthRateLimitProperties(int permits, Duration window) {

    public AuthRateLimitProperties {
        permits = permits <= 0 ? 10 : permits;
        window = window == null ? Duration.ofMinutes(1) : window;
    }
}
