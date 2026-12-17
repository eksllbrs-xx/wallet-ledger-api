package io.github.eksllbrsxx.ledger.auth;

import io.github.eksllbrsxx.ledger.common.ApiException;
import java.time.Clock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final Clock clock;

    /** Checked when the email is unknown, so a wrong email takes as long as a wrong password. */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = passwords.encode("not-a-real-password-only-for-timing");
    }

    @Transactional
    public User register(String email, String password, String fullName, UserRole role) {
        if (users.findByEmail(User.normalizeEmail(email)).isPresent()) {
            throw emailTaken();
        }

        try {
            return users.saveAndFlush(new User(email, passwords.encode(password), fullName, role, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            throw emailTaken(); // two sign-ups with the same email at the same moment: the unique index decides
        }
    }

    /** Same answer for an unknown email and a wrong password, so the API doesn't reveal who has an account. */
    @Transactional(readOnly = true)
    public TokenService.AccessToken login(String email, String password) {
        var user = users.findByEmail(User.normalizeEmail(email));
        var matches = passwords.matches(password, user.map(User::getPasswordHash).orElse(dummyHash));
        if (user.isEmpty() || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sign-in failed", "Invalid email or password.");
        }

        return tokens.issue(user.get());
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("Email taken", "An account with this email already exists.");
    }
}
