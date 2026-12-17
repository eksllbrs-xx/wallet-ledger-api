package io.github.eksllbrsxx.ledger.wallet;

public enum WalletStatus {
    ACTIVE,
    /** No money in or out until an admin unfreezes it. */
    FROZEN
}
