package io.github.eksllbrsxx.ledger.support;

import io.github.eksllbrsxx.ledger.TestcontainersConfiguration;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Clock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * The app on a random port against PostgreSQL in Docker, with a movable clock. Test classes
 * that use this annotation unchanged share one application context (and one database).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({TestcontainersConfiguration.class, IntegrationTest.ClockOverride.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "ledger.jwt.signing-key=test-only-signing-key-0123456789-abcdefghijklmnop",
        "ledger.seed-admin.email=" + TestApi.ADMIN_EMAIL,
        "ledger.seed-admin.password=" + TestApi.ADMIN_PASSWORD,
        "ledger.auth.rate-limit.permits=100000"})
public @interface IntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    class ClockOverride {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Clock.systemUTC().instant());
        }
    }
}
