package io.github.eksllbrsxx.ledger.wallet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

final class WalletDtos {

    private WalletDtos() {
    }

    record OpenWalletRequest(@NotBlank @Size(max = 50) String name) {
    }

    record StatusChangeRequest(@NotBlank @Size(min = 3, max = 200) String reason) {
    }

    /** {@code balance} is a decimal string with two decimals, e.g. {@code "1250.50"} (ADR-001). */
    record WalletResponse(UUID id, UUID ownerId, String name, String currency, String balance, WalletStatus status, Instant createdAt) {
        static WalletResponse from(Wallet w) {
            return new WalletResponse(w.getId(), w.getOwnerId(), w.getName(), w.getAccount().getCurrency(),
                    w.getAccount().getBalance().toString(), w.getStatus(), w.getCreatedAt());
        }
    }

    record StatusChangeResponse(WalletStatus from, WalletStatus to, String actor, String reason, Instant changedAt) {
        static StatusChangeResponse from(WalletStatusChange c) {
            return new StatusChangeResponse(c.getFromStatus(), c.getToStatus(), c.getActor(), c.getReason(), c.getChangedAt());
        }
    }
}
