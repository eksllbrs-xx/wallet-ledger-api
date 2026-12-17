package io.github.eksllbrsxx.ledger;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.eksllbrsxx.ledger.support.IntegrationTest;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The database's own rules, tested with raw SQL that bypasses the Java code (ADR-005). If a
 * future bug or a manual fix tries to break them, PostgreSQL refuses.
 */
@IntegrationTest
class SchemaIntegrationTest {

    @Autowired
    JdbcClient jdbc;

    private long insertAccount(String kind) {
        return jdbc.sql("INSERT INTO accounts (code, kind, created_at) VALUES (?, ?, now()) RETURNING id")
                .params("test:" + UUID.randomUUID(), kind).query(Long.class).single();
    }

    @Test
    void a_wallet_account_cannot_go_below_zero_but_a_system_account_can() {
        var wallet = insertAccount("WALLET");
        var system = insertAccount("SYSTEM");

        jdbc.sql("UPDATE accounts SET balance = -100 WHERE id = ?").param(system).update(); // allowed (ADR-002)
        assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET balance = -1 WHERE id = ?").param(wallet).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("accounts_wallet_balance_not_negative");
    }

    @Test
    void emails_are_unique_ignoring_case_even_without_the_java_code() {
        var sql = "INSERT INTO users (id, email, password_hash, full_name, role, created_at) VALUES (?, ?, 'x', 'X', 'CUSTOMER', ?)";
        var email = "case-" + UUID.randomUUID() + "@example.com";
        var now = Timestamp.from(Instant.now());
        jdbc.sql(sql).params(UUID.randomUUID(), email, now).update();

        assertThatThrownBy(() -> jdbc.sql(sql).params(UUID.randomUUID(), email.toUpperCase(), now).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_email_lower_uk");
    }

    @Test
    void unknown_roles_and_statuses_are_rejected() {
        var sql = "INSERT INTO users (id, email, password_hash, full_name, role, created_at) VALUES (?, ?, 'x', 'X', 'ROOT', now())";

        assertThatThrownBy(() -> jdbc.sql(sql).params(UUID.randomUUID(), UUID.randomUUID() + "@example.com").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
