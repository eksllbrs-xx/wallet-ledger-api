package io.github.eksllbrsxx.ledger.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.eksllbrsxx.ledger.support.IntegrationTest;
import io.github.eksllbrsxx.ledger.support.MutableClock;
import io.github.eksllbrsxx.ledger.support.TestApi;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

/** Its own application context (a low limit), so the many sign-ins in other tests don't count here. */
@IntegrationTest
@TestPropertySource(properties = {"ledger.auth.rate-limit.permits=3", "ledger.auth.rate-limit.window=1m"})
class AuthRateLimitIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    MutableClock clock;

    @Test
    void the_fourth_attempt_in_a_minute_is_refused_until_the_window_passes() {
        var api = new TestApi(port);

        var first3 = new int[] {
            api.login("a@example.com", "wrong-password").status(),
            api.login("a@example.com", "wrong-password").status(),
            api.login("a@example.com", "wrong-password").status()};
        var fourth = api.login("a@example.com", "wrong-password");

        assertThat(first3).containsOnly(401);
        assertThat(fourth.status()).isEqualTo(429);
        assertThat(fourth.headers().getFirst("Retry-After")).matches("[1-9][0-9]*");
        assertThat(fourth.headers().getContentType()).hasToString("application/problem+json");
        assertThat(api.get("/actuator/health").status()).isEqualTo(200); // other routes are not limited

        clock.advance(Duration.ofSeconds(61));
        assertThat(api.login("a@example.com", "wrong-password").status()).isEqualTo(401);
    }
}
