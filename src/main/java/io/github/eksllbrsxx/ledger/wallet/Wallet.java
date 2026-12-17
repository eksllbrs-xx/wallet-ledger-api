package io.github.eksllbrsxx.ledger.wallet;

import io.github.eksllbrsxx.ledger.common.ApiException;
import io.github.eksllbrsxx.ledger.ledger.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wallets")
public class Wallet {

    public static final int MAX_PER_CUSTOMER = 5;

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private Account account;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WalletStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Wallet() {
        // for JPA
    }

    public Wallet(UUID id, UUID ownerId, Account account, String name, Instant createdAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.account = account;
        this.name = name.strip();
        this.status = WalletStatus.ACTIVE;
        this.createdAt = createdAt;
    }

    /** The ledger account code for a wallet, e.g. {@code wallet:0b9f…}. */
    public static String accountCode(UUID walletId) {
        return "wallet:" + walletId;
    }

    /** Changes the status and returns the audit record for it. Freezing a frozen wallet (or the reverse) is a 409. */
    WalletStatusChange changeStatus(WalletStatus to, String actor, String reason, Instant now) {
        if (status == to) {
            throw ApiException.conflict("No change", "The wallet is already " + to + ".");
        }

        var change = new WalletStatusChange(id, status, to, actor, reason.strip(), now);
        status = to;
        return change;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public Account getAccount() {
        return account;
    }

    public String getName() {
        return name;
    }

    public WalletStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
