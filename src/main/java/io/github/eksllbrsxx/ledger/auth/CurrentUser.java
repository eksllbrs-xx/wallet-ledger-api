package io.github.eksllbrsxx.ledger.auth;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Who is calling, read from the validated access token. */
public record CurrentUser(UUID id, boolean admin) {

    public static CurrentUser from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new IllegalStateException("Expected a JWT-authenticated request");
        }

        var admin = jwt.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + UserRole.ADMIN.name()));
        return new CurrentUser(UUID.fromString(jwt.getToken().getSubject()), admin);
    }

    /** How this user is written in audit records, e.g. {@code admin:5f0c…}. */
    public String actor() {
        return (admin ? "admin:" : "customer:") + id;
    }
}
