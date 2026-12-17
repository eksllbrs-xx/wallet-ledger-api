package io.github.eksllbrsxx.ledger.ledger;

import io.github.eksllbrsxx.ledger.common.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A ledger account. Its balance is the sum of its postings, kept up to date in the same
 * transaction as each posting and checked by the reconciliation job.
 */
@Entity
@Table(name = "accounts")
public class Account {

    public static final String CURRENCY = "PHP";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountKind kind;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private long balance;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    public Account(String code, AccountKind kind, Instant createdAt) {
        this.code = code;
        this.kind = kind;
        this.currency = CURRENCY;
        this.balance = 0;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public AccountKind getKind() {
        return kind;
    }

    public String getCurrency() {
        return currency;
    }

    public Money getBalance() {
        return Money.ofCentavos(balance);
    }
}
