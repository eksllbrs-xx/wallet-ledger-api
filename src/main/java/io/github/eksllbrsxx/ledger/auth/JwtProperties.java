package io.github.eksllbrsxx.ledger.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access-token settings ({@code ledger.jwt.*}). The signing key comes from the environment
 * ({@code LEDGER_JWT_SIGNING_KEY}); the app refuses to start without one, or with one shorter
 * than 32 bytes, which HS256 needs to be secure.
 */
@ConfigurationProperties("ledger.jwt")
public record JwtProperties(String signingKey, Duration accessTokenLifetime, String issuer) {

    public JwtProperties {
        if (signingKey == null || signingKey.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "Set ledger.jwt.signing-key (LEDGER_JWT_SIGNING_KEY) to a random value of at least 32 bytes, e.g. `openssl rand -base64 48`.");
        }

        accessTokenLifetime = accessTokenLifetime == null ? Duration.ofMinutes(60) : accessTokenLifetime;
        issuer = issuer == null || issuer.isBlank() ? "wallet-ledger-api" : issuer;
    }
}
