# Wallet Ledger API: architecture

## 1. System overview

```mermaid
flowchart LR
    C[Client<br/>Swagger UI, curl, app] -->|HTTPS + JWT| API
    subgraph API[Spring Boot application]
        SEC[Security<br/>JWT resource server, roles]
        CTRL[Controllers<br/>auth, wallets, movements, admin]
        IDEM[Idempotency<br/>Idempotency-Key gate]
        LEDGER[Ledger service<br/>postings, locks, limits]
        REC[Reconciliation job<br/>scheduled + on demand]
    end
    SEC --> CTRL --> IDEM --> LEDGER
    LEDGER -->|SELECT … FOR UPDATE<br/>in account-id order| DB[(PostgreSQL 18)]
    REC --> DB
    DB -. triggers .- DB
```

One Spring Boot application and one PostgreSQL database. There is no message broker or cache: the hard part of this domain is consistency, and a single database transaction per money movement is the simplest way to get it right.

## 2. How money moves

A transfer of ₱500 with a ₱10 fee from wallet A to wallet B is **one journal entry with three postings**:

| Account | Amount (centavos) | Meaning |
|---|---:|---|
| Wallet A | −51 000 | ₱510 leaves A |
| Wallet B | +50 000 | ₱500 arrives at B |
| Fee income | +1 000 | ₱10 fee |
| **Sum** | **0** | the entry balances |

Postings are **signed**: a positive amount increases the account's balance, a negative one decreases it. Every entry sums to zero, so the sum of all balances is always zero. Money from outside enters through `cash-in clearing`, whose balance goes negative by the same amount; that negative number is the total the system owes to wallet holders (ADR-002).

```mermaid
sequenceDiagram
    autonumber
    participant Cl as Client
    participant A as API
    participant DB as PostgreSQL
    Cl->>A: POST /api/transfers (Idempotency-Key)
    A->>DB: BEGIN; claim idempotency key (insert first)
    A->>DB: SELECT … FOR UPDATE accounts A, B, fee (ordered by id)
    A->>A: checks: wallets active, balance ≥ amount + fee, daily limit
    A->>DB: INSERT journal_entry + 3 postings (with balance_after)
    A->>DB: UPDATE account balances; store response on the key
    A->>DB: COMMIT (deferred trigger: entry sums to zero?)
    A-->>Cl: 201 transfer
```

## 3. Database schema

```mermaid
erDiagram
    USERS ||--o{ WALLETS : owns
    WALLETS ||--|| ACCOUNTS : "is backed by"
    ACCOUNTS ||--o{ POSTINGS : has
    JOURNAL_ENTRIES ||--|{ POSTINGS : "made of (≥ 2, sum 0)"
    JOURNAL_ENTRIES |o--o| JOURNAL_ENTRIES : reverses
    WALLETS ||--o{ WALLET_STATUS_CHANGES : "audited by"
    USERS ||--o{ IDEMPOTENCY_KEYS : sends

    USERS { uuid id PK; text email UK; text password_hash; text full_name; text role; timestamptz created_at }
    WALLETS { uuid id PK; uuid owner_id FK; bigint account_id FK,UK; text name; text status; timestamptz created_at }
    ACCOUNTS { bigint id PK; text code UK; text kind; char3 currency; bigint balance; timestamptz created_at }
    JOURNAL_ENTRIES { uuid id PK; text type; text description; uuid created_by; uuid reverses_entry_id FK,UK; timestamptz created_at }
    POSTINGS { bigint id PK; uuid entry_id FK; bigint account_id FK; bigint amount; bigint balance_after; timestamptz created_at }
    WALLET_STATUS_CHANGES { bigint id PK; uuid wallet_id FK; text from_status; text to_status; text actor; text reason; timestamptz at }
    IDEMPOTENCY_KEYS { uuid user_id PK; text key PK; text request_hash; int response_status; jsonb response_body; timestamptz created_at }
    RECONCILIATION_REPORTS { bigint id PK; timestamptz started_at; timestamptz finished_at; int accounts_checked; int entries_checked; jsonb differences; boolean ok }
```

### Invariants and where they are enforced

| Invariant | Java | PostgreSQL |
|---|---|---|
| An entry's postings sum to zero, with at least two postings | `JournalEntry` builder refuses to build otherwise | Deferred constraint trigger checks each entry at `COMMIT` |
| Postings and entries are never changed | No update or delete code paths | `BEFORE UPDATE OR DELETE` triggers raise an error (and `TRUNCATE` is blocked) |
| A wallet balance is never negative | Balance check under the row lock | `CHECK (kind <> 'WALLET' OR balance >= 0)` |
| A transfer is reversed at most once | Checked under lock | `UNIQUE (reverses_entry_id)` |
| No zero postings | `Money` rejects it | `CHECK (amount <> 0)` |
| Stored balance = sum of postings | Updated in the same transaction | Verified by the reconciliation job |

## 4. Concurrency

- Each money movement is **one transaction**. It locks every account it touches with `SELECT … FOR UPDATE`, **always in ascending account-id order**. Two transfers A→B and B→A therefore lock in the same order and cannot deadlock (ADR-003).
- The balance and daily-limit checks happen **after** the locks are taken, so they see the latest committed state.
- The idempotency key row is inserted first in the same transaction; its primary key decides which of several simultaneous retries does the work (ADR-004).

## 5. Folder structure

```
src/main/java/io/github/eksllbrsxx/ledger/
  LedgerApplication.java
  common/          # ProblemDetails handler, clock, money parsing
  auth/            # register, login, JWT issuing, security config, admin seeding
  wallet/          # wallets: open, list, freeze/unfreeze, ownership checks
  ledger/          # accounts, journal entries, postings, LedgerService (locks, posting)
  movement/        # top-up, transfer, withdrawal, reversal endpoints and rules (fees, limits)
  idempotency/     # Idempotency-Key gate
  statement/       # balances and statements
  reconciliation/  # scheduled and on-demand checks, reports
src/main/resources/
  application.yml
  db/migration/    # Flyway SQL: tables, constraints, triggers
src/test/java/...  # unit tests (no Spring) and integration tests (Testcontainers PostgreSQL)
docs/              # requirements, architecture, decisions
```

Packages are by feature, not by layer, so everything about transfers sits together. The domain types (`Money`, `JournalEntry`) are plain Java with no Spring, so they are unit-tested without a container.

## 6. API

✅ available now · ⏳ planned for a later step

| | Method | Path | Role | Purpose |
|---|---|---|---|---|
| ✅ | POST | `/api/auth/register` · `/api/auth/login` | public | Sign up, sign in (rate-limited per client address) |
| ✅ | GET | `/api/auth/me` | signed in | The signed-in user |
| ✅ | GET · POST | `/api/wallets` | customer | List own wallets / open a wallet (at most 5) |
| ✅ | GET | `/api/wallets/{id}` · `/api/wallets/{id}/status-changes` | owner / admin | Wallet with balance / freeze and unfreeze history |
| ⏳ | GET | `/api/wallets/{id}/statement?from&to&page` | owner / admin | Statement with running balance |
| ⏳ | POST | `/api/wallets/{id}/top-ups` · `/api/wallets/{id}/withdrawals` | owner | Simulated cash-in / cash-out (Idempotency-Key) |
| ⏳ | POST | `/api/transfers` | customer | Transfer between wallets (Idempotency-Key) |
| ⏳ | GET | `/api/entries/{id}` | owner / admin | One journal entry with its postings |
| ✅ | GET | `/api/admin/wallets?status&page&pageSize` | admin | All wallets, paged, optionally by status |
| ✅ | POST | `/api/admin/wallets/{id}/freeze` · `/unfreeze` | admin | Freeze / unfreeze, with a reason |
| ⏳ | POST | `/api/admin/entries/{id}/reverse` | admin | Reverse a transfer (Idempotency-Key) |
| ⏳ | POST · GET | `/api/admin/reconciliations` | admin | Run a check now / list reports |
| ✅ | GET | `/actuator/health` · `/actuator/health/readiness` | public | Liveness / readiness |

## 7. Development plan

| Step | Milestone | Done when | Example commits |
|---|---|---|---|
| 1 ✅ | **Skeleton** | App starts against PostgreSQL in Compose; Flyway runs; health checks; ProblemDetails; CI green | `chore: create Spring Boot project` · `ci: build and test on push` |
| 2 ✅ | **Auth & wallets** | Register / login with JWT, seeded admin, rate limit; open and list wallets; freeze / unfreeze with audit | `feat(auth): issue JWTs on login` · `feat(wallet): open and list wallets` |
| 3 | **Ledger core** | Money type, entries and postings, DB triggers, top-up and transfer with fees, idempotency, concurrency tests | `feat(ledger): post balanced journal entries` · `test: race 200 transfers between two wallets` |
| 4 | **More movements & reading** | Withdrawals, daily limit, reversals, statements with running balance | `feat(movement): reverse a transfer once` · `feat(statement): statement with running balance` |
| 5 | **Reconciliation & docs** | Scheduled and on-demand reconciliation, README, review | `feat(reconciliation): verify trial balance daily` · `docs: write README` |
