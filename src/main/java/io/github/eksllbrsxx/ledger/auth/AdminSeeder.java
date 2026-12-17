package io.github.eksllbrsxx.ledger.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin from configuration ({@code ledger.seed-admin.email} / {@code .password})
 * if no account with that email exists yet. Nothing happens when the settings are empty.
 */
@Component
class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final AuthService auth;
    private final UserRepository users;
    private final String email;
    private final String password;

    AdminSeeder(AuthService auth, UserRepository users,
            @Value("${ledger.seed-admin.email:}") String email, @Value("${ledger.seed-admin.password:}") String password) {
        this.auth = auth;
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank()) {
            return;
        }

        if (password.length() < 12) {
            throw new IllegalStateException("ledger.seed-admin.password must be at least 12 characters.");
        }

        if (users.findByEmail(User.normalizeEmail(email)).isEmpty()) {
            auth.register(email, password, "Administrator", UserRole.ADMIN);
            log.info("Created the administrator account {}", User.normalizeEmail(email));
        }
    }
}
