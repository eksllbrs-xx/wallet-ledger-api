# Wallet Ledger API: requirements

## 1. Problem

A digital wallet (a GCash- or PayPal-style balance) looks like a number per user. Behind it, money must never be created or lost: every peso that leaves one wallet has to arrive somewhere else, balances can't go negative, a retried request must not move money twice, and two transfers at the same moment must not overwrite each other. When something does go wrong, the history has to show exactly what happened, so records are never edited or deleted.

Accounting solved this centuries ago with **double-entry bookkeeping**. This project is a REST API for wallets built on a double-entry ledger, with the correctness rules enforced in code **and** in the database, and proven by tests.

## 2. Objectives

- Show a Java / Spring Boot backend built the way a fintech team would expect: explicit money handling, immutable records, database-enforced invariants, idempotent writes, and concurrency that is tested rather than assumed.
- Keep it runnable by anyone for free: PostgreSQL in Docker, no bank, payment or SMS provider accounts.

## 3. Users

| Role | Who | Can |
|---|---|---|
| **Customer** | Wallet owner | Open wallets, top up (simulated), transfer, withdraw (simulated), see balances and statements |
| **Admin** | Operations staff | Freeze / unfreeze wallets, reverse a transfer, run and read reconciliation reports |

## 4. Functional requirements

### Accounts and wallets
- FR-1 Customers register and sign in with email and password; the API returns a JWT access token. The first admin is seeded from configuration.
- FR-2 A customer can open wallets (at most 5) in **PHP**. Each wallet is backed by a ledger account.
- FR-3 An admin can **freeze** a wallet (no money in or out) and unfreeze it. Freezing is recorded with who did it and why.

### Ledger
- FR-4 Every money movement is a **journal entry** made of two or more **postings**. The postings of one entry always **sum to zero** (debits equal credits).
- FR-5 Journal entries and postings are **append-only**: never updated or deleted. Mistakes are fixed with a new, reversing entry.
- FR-6 Besides wallet accounts, the ledger has **system accounts**: `cash-in clearing` (money received from outside), `cash-out clearing` (money paid out) and `fee income`.
- FR-7 Amounts are stored as whole **centavos** (`bigint`). The API accepts and returns decimal strings with at most two decimals (`"1250.50"`); a third decimal is rejected, never rounded.

### Money movements
- FR-8 **Top-up** (simulated cash-in): credits a wallet from `cash-in clearing`. Limits: ₱1.00 to ₱50,000.00 per top-up.
- FR-9 **Transfer**: moves money from one of the customer's wallets to any active wallet. A flat fee (configurable, default ₱0.00) goes to `fee income` as a third posting. Rejected with `409` if the balance (amount + fee) is not enough.
- FR-10 **Withdrawal** (simulated cash-out): debits a wallet to `cash-out clearing`.
- FR-11 Every money movement requires an **`Idempotency-Key`** header. Repeating a request with the same key returns the original result and moves no money; the same key with a different body returns `422`.
- FR-12 A **daily outgoing limit** per wallet (default ₱100,000.00, Asia/Manila calendar day) covers transfers and withdrawals together.
- FR-13 An admin can **reverse** a transfer: a new entry with the opposite postings, linked to the original. A transfer can be reversed once, and only if the receiving wallet still has the money.

### Reading
- FR-14 Wallet balance, and a **statement** for a date range: opening balance, each posting with a running balance, closing balance, paged.
- FR-15 Customers see only their own wallets and entries (others are `404`); admins see all.

### Reconciliation
- FR-16 A reconciliation check (scheduled daily, and on demand by an admin) verifies that:
  - every journal entry sums to zero;
  - each account's stored balance equals the sum of its postings;
  - all accounts together sum to zero (the trial balance).
  It stores a report and logs an error for every difference found.

## 5. Non-functional requirements

| ID | Area | Requirement |
|---|---|---|
| NFR-1 | Correctness | No money created or lost under concurrency: tests run hundreds of simultaneous transfers between the same wallets and check every balance and the trial balance afterwards |
| NFR-2 | Correctness | Invariants enforced by PostgreSQL as well as Java: balanced entries (deferred constraint trigger), append-only postings (trigger), non-negative wallet balances (`CHECK`) |
| NFR-3 | Reliability | Idempotent money movements, proven by duplicate and concurrent-retry tests; no deadlocks (accounts are locked in a fixed order) |
| NFR-4 | Security | BCrypt password hashes, JWT with role checks, ownership checks on every wallet read and write, rate-limited auth endpoints, no secrets in the repo |
| NFR-5 | API quality | RFC 9457 ProblemDetails for every error, OpenAPI document and Swagger UI |
| NFR-6 | Testing | Unit tests for money and posting rules; integration tests against real PostgreSQL (Testcontainers) |
| NFR-7 | Operability | Structured logs, health and readiness endpoints (Spring Boot Actuator), configuration through environment variables, Docker Compose |
| NFR-8 | Cost | Free, open-source software only; nothing to sign up for |

## 6. Tech stack

| Choice | Why |
|---|---|
| **Java 21** (LTS) | Current long-term-support release; records and pattern matching keep domain code short |
| **Spring Boot 4.2** (Web MVC, Data JPA, Security, Validation, Actuator) | The most common Java backend stack in job ads |
| **PostgreSQL 18** | Deferred constraint triggers let the database itself reject an unbalanced entry at commit; `SELECT … FOR UPDATE` row locks; widely used in fintech |
| **Flyway** | Versioned SQL migrations, so triggers and constraints are written as plain SQL and reviewed |
| **Spring Security OAuth2 Resource Server** | Standard JWT validation instead of a hand-written filter |
| **springdoc-openapi** | OpenAPI document and Swagger UI from the code |
| **JUnit 5, AssertJ, Testcontainers** | Integration tests against the same database engine as production |
| **Maven** (with wrapper) | The build tool most Java teams use; the wrapper means no install needed |
| **Docker Compose, GitHub Actions** | One-command local run; CI on every push |

## 7. Out of scope (v1)

Real bank or payment-provider integration, KYC / identity checks, multiple currencies and FX, interest, cards, refresh tokens, a frontend, notifications.
