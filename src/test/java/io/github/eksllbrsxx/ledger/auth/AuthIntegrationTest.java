package io.github.eksllbrsxx.ledger.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.eksllbrsxx.ledger.support.IntegrationTest;
import io.github.eksllbrsxx.ledger.support.MutableClock;
import io.github.eksllbrsxx.ledger.support.TestApi;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

@IntegrationTest
class AuthIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    MutableClock clock;

    TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(port);
    }

    private static String email() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    @Test
    void a_customer_registers_signs_in_and_reads_their_profile() {
        var email = email();

        var registered = api.register(email);
        var login = api.login(email, TestApi.PASSWORD);
        var me = api.as(login.text("accessToken")).get("/api/auth/me");

        assertThat(registered.status()).isEqualTo(201);
        assertThat(registered.text("role")).isEqualTo("CUSTOMER");
        assertThat(registered.body()).doesNotContain("password");
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.text("tokenType")).isEqualTo("Bearer");
        assertThat(login.json().path("expiresIn").asLong()).isEqualTo(3600);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.text("email")).isEqualTo(email);
        assertThat(me.text("id")).isEqualTo(registered.text("id"));
    }

    @Test
    void emails_are_unique_regardless_of_case() {
        var email = email();
        api.register(email);

        var again = api.register(email.toUpperCase());

        assertThat(again.status()).isEqualTo(409);
        assertThat(again.text("title")).isEqualTo("Email taken");
        assertThat(api.login(email.toUpperCase(), TestApi.PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void simultaneous_sign_ups_with_one_email_create_one_account() throws Exception {
        var email = email();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var futures = IntStream.range(0, 8).mapToObj(i -> pool.submit(() -> api.register(email).status())).toList();
            var statuses = futures.stream().map(f -> {
                try {
                    return f.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();

            assertThat(statuses).containsOnly(201, 409).filteredOn(s -> s == 201).hasSize(1);
        }
    }

    @Test
    void invalid_sign_ups_list_every_bad_field() {
        var response = api.post("/api/auth/register", Map.of("email", "not-an-email", "password", "short", "fullName", ""));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.headers().getContentType()).hasToString("application/problem+json");
        assertThat(response.json().path("errors").propertyNames()).containsExactlyInAnyOrder("email", "password", "fullName");
    }

    @Test
    void a_wrong_password_and_an_unknown_email_get_the_same_answer() {
        var email = email();
        api.register(email);

        var wrongPassword = api.login(email, "not-the-password");
        var unknownEmail = api.login(email(), TestApi.PASSWORD);

        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(unknownEmail.status()).isEqualTo(401);
        assertThat(wrongPassword.text("detail")).isEqualTo(unknownEmail.text("detail")).isEqualTo("Invalid email or password.");
    }

    @Test
    void protected_routes_need_a_valid_token() {
        var token = api.newCustomer();
        var real = api.login(TestApi.ADMIN_EMAIL, TestApi.ADMIN_PASSWORD).text("accessToken");
        var tampered = real.substring(0, real.length() - 4) + (real.endsWith("AAAA") ? "BBBB" : "AAAA");

        var none = api.get("/api/auth/me");
        var garbage = api.as("not-a-jwt").get("/api/auth/me");
        var bad = api.as(tampered).get("/api/auth/me");

        assertThat(token.get("/api/auth/me").status()).isEqualTo(200);
        for (var response : new TestApi.Response[] {none, garbage, bad}) {
            assertThat(response.status()).isEqualTo(401);
            assertThat(response.headers().getContentType()).hasToString("application/problem+json");
            assertThat(response.headers().getFirst("WWW-Authenticate")).startsWith("Bearer");
        }
    }

    @Test
    void a_token_stops_working_after_60_minutes() {
        var customer = api.newCustomer();
        assertThat(customer.get("/api/auth/me").status()).isEqualTo(200);

        clock.advance(Duration.ofMinutes(62)); // past the lifetime plus the validator's 60-second skew allowance
        try {
            assertThat(customer.get("/api/auth/me").status()).isEqualTo(401);
        } finally {
            clock.advance(Duration.ofMinutes(-62)); // other tests share this clock
        }
    }

    @Test
    void the_seeded_admin_can_sign_in_with_the_admin_role() {
        var login = api.login(TestApi.ADMIN_EMAIL, TestApi.ADMIN_PASSWORD);

        var me = api.as(login.text("accessToken")).get("/api/auth/me");

        assertThat(me.text("role")).isEqualTo("ADMIN");
    }

    @Test
    void customers_cannot_reach_admin_routes() {
        var response = api.newCustomer().get("/api/admin/wallets");

        assertThat(response.status()).isEqualTo(403);
        assertThat(response.headers().getContentType()).hasToString("application/problem+json");
    }
}
