package io.github.eksllbrsxx.ledger.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One clock for the whole app. Code asks for the time through this bean instead of calling
 * {@code Instant.now()}, so tests can fix the time (for example, to test the daily limit
 * across midnight in Manila).
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
