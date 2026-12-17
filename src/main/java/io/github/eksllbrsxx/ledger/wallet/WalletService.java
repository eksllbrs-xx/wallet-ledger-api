package io.github.eksllbrsxx.ledger.wallet;

import io.github.eksllbrsxx.ledger.auth.CurrentUser;
import io.github.eksllbrsxx.ledger.auth.UserRepository;
import io.github.eksllbrsxx.ledger.common.ApiException;
import io.github.eksllbrsxx.ledger.ledger.Account;
import io.github.eksllbrsxx.ledger.ledger.AccountKind;
import io.github.eksllbrsxx.ledger.ledger.AccountRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {

    private final WalletRepository wallets;
    private final WalletStatusChangeRepository statusChanges;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final Clock clock;

    WalletService(WalletRepository wallets, WalletStatusChangeRepository statusChanges, AccountRepository accounts,
            UserRepository users, Clock clock) {
        this.wallets = wallets;
        this.statusChanges = statusChanges;
        this.accounts = accounts;
        this.users = users;
        this.clock = clock;
    }

    /**
     * Opens a wallet with its own ledger account. The customer's row is locked first, so ten
     * simultaneous requests can't all see "4 wallets" and create ten (FR-2: at most 5).
     */
    @Transactional
    public Wallet open(UUID ownerId, String name) {
        users.lockById(ownerId).orElseThrow(() -> ApiException.notFound("The user"));
        if (wallets.countByOwnerId(ownerId) >= Wallet.MAX_PER_CUSTOMER) {
            throw ApiException.conflict("Wallet limit reached", "A customer can have at most " + Wallet.MAX_PER_CUSTOMER + " wallets.");
        }

        var now = clock.instant();
        var id = UUID.randomUUID();
        var account = accounts.save(new Account(Wallet.accountCode(id), AccountKind.WALLET, now));
        return wallets.save(new Wallet(id, ownerId, account, name, now));
    }

    @Transactional(readOnly = true)
    public List<Wallet> listOwn(UUID ownerId) {
        return wallets.findByOwnerIdOrderByCreatedAtAscIdAsc(ownerId);
    }

    @Transactional(readOnly = true)
    public Page<Wallet> listAll(WalletStatus status, Pageable pageable) {
        return status == null ? wallets.findAll(pageable) : wallets.findByStatus(status, pageable);
    }

    /** The owner and admins can see a wallet. Anyone else gets 404, as if it didn't exist (FR-15). */
    @Transactional(readOnly = true)
    public Wallet get(UUID walletId, CurrentUser caller) {
        return wallets.findById(walletId)
                .filter(w -> caller.admin() || w.getOwnerId().equals(caller.id()))
                .orElseThrow(() -> ApiException.notFound("The wallet"));
    }

    @Transactional(readOnly = true)
    public List<WalletStatusChange> statusHistory(UUID walletId, CurrentUser caller) {
        get(walletId, caller); // visibility check
        return statusChanges.findByWalletIdOrderByIdAsc(walletId);
    }

    /** Freezes or unfreezes a wallet and records who did it and why (FR-3). Admins only (route rule). */
    @Transactional
    public Wallet changeStatus(UUID walletId, WalletStatus to, String reason, CurrentUser admin) {
        var wallet = wallets.lockById(walletId).orElseThrow(() -> ApiException.notFound("The wallet"));
        statusChanges.save(wallet.changeStatus(to, admin.actor(), reason, clock.instant()));
        return wallet;
    }
}
