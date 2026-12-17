package io.github.eksllbrsxx.ledger.ledger;

public enum AccountKind {
    /** Backs a customer's wallet; its balance can never go below zero. */
    WALLET,
    /** Belongs to the operator (cash-in / cash-out clearing, fee income); may go negative (ADR-002). */
    SYSTEM
}
