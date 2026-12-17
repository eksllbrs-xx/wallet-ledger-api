package io.github.eksllbrsxx.ledger.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    @Test
    void refuses_a_missing_or_short_signing_key() {
        assertThatThrownBy(() -> new JwtProperties(null, null, null)).hasMessageContaining("LEDGER_JWT_SIGNING_KEY");
        assertThatThrownBy(() -> new JwtProperties("x".repeat(31), null, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void fills_in_defaults() {
        var properties = new JwtProperties("x".repeat(32), null, " ");

        assertThat(properties.accessTokenLifetime()).isEqualTo(Duration.ofMinutes(60));
        assertThat(properties.issuer()).isEqualTo("wallet-ledger-api");
    }
}
