# Design decisions

Short records of the choices that shape this project: what was decided, why, and what it costs. Each one says how it is (or will be) verified.

## ADR-001: Money as whole centavos in a `long`

**Context.** Floating-point numbers can't represent most decimal amounts exactly (`0.1 + 0.2 != 0.3`). `BigDecimal` is exact but easy to misuse (scale, rounding mode, `equals` vs `compareTo`).

**Decision.** A small `Money` value type holds centavos in a `long` and is stored as `bigint`. The API takes and returns decimal strings (`"1250.50"`). Parsing is strict: more than two decimals, exponents, or a value outside the allowed range is a `400`, never silently rounded. Additions use `Math.addExact`, so an overflow throws instead of wrapping.

**Consequences.** Arithmetic is exact and fast, and the database stores plain integers. A `long` holds about ₱92 quadrillion, far beyond any limit here. Supporting currencies with three decimals would need a per-currency scale (out of scope).

**Verified by.** Unit tests for parsing, formatting, overflow and rejected inputs.

## ADR-002: Signed double-entry postings

**Context.** Classic bookkeeping uses debit and credit columns and a "normal balance" per account type. That is correct but makes every query and test think about two columns and account types.

**Decision.** Each posting has one signed amount: positive increases the account's balance, negative decreases it. A journal entry must have at least two postings that sum to zero. Money from outside the system enters through the `cash-in clearing` system account, which goes negative by the same amount (it represents what the system owes to wallet holders), and leaves through `cash-out clearing`.

**Consequences.** "Does it balance?" is a single `SUM(amount) = 0`, for one entry or for the whole ledger (the trial balance). Readers used to debit/credit need one sentence of explanation, which the README gives. Debit/credit views could be derived later from the sign.

**Verified by.** Unit tests on the entry builder; the deferred database trigger; the reconciliation job (FR-16).

## ADR-003: Lock accounts in id order inside one transaction

**Context.** Two transfers running at once must not both read a balance of ₱100 and both spend it. Optimistic locking (a version column) is safe but makes the losing request fail or retry; for popular wallets (a merchant receiving many payments) retries pile up.

**Decision.** A money movement runs in one transaction that takes `SELECT … FOR UPDATE` row locks on every account it touches, sorted by account id, before reading balances. Concurrent movements on the same account wait for each other instead of failing.

**Consequences.** Correct by construction and no retry logic. The cost is that movements on one account run one at a time; at this project's scale that is fine, and it is how many real ledgers start. Locking in a fixed order means A→B and B→A cannot deadlock. A planned experiment will lock in request order instead, to show the deadlocks this prevents.

**Verified by.** Concurrency tests (step 3): hundreds of simultaneous transfers in both directions between the same wallets, then every balance and the trial balance are checked.

## ADR-004: Idempotency keys stored in the same transaction as the money movement

**Context.** Mobile clients retry when a response is lost. A retried transfer must not move money twice.

**Decision.** Money movements require an `Idempotency-Key` header. The key row `(user, key)` is inserted **first**, in the same transaction as the journal entry, together with a hash of the request. The finished response is stored on that row before commit. A repeat with the same key and body returns the stored response; with a different body, `422`. A simultaneous duplicate waits on the key's primary key and then sees the stored response.

**Consequences.** Exactly-once effects without a separate lock service. Keys are kept for 24 hours, then deleted by a cleanup job. The same pattern was used in OrderFlow's checkout (C#), which made it straightforward to carry over.

**Verified by.** Tests for replay, different-body reuse, and 10 simultaneous copies of one request (step 3).

## ADR-005: Invariants in the database as well as in Java

**Context.** Application code is where most bugs are. A future endpoint, a manual SQL fix or a bug could write an unbalanced entry or edit history.

**Decision.** PostgreSQL enforces the core rules itself (Flyway SQL migrations):
- a **deferred constraint trigger** rejects, at commit, any journal entry whose postings don't sum to zero or that has fewer than two postings;
- triggers reject `UPDATE`, `DELETE` and `TRUNCATE` on postings and journal entries;
- `CHECK` constraints: wallet balances ≥ 0, posting amounts ≠ 0;
- `UNIQUE (reverses_entry_id)`: a transfer is reversed at most once.

**Consequences.** Some rules are written twice (Java for clear error messages, SQL as the safety net). Tests that need to "break" data must go through raw SQL, and the triggers make even that fail, which is the point. This ties the project to PostgreSQL, which is acceptable.

**Verified by.** Integration tests that try raw SQL inserts and updates that break each rule and expect the database to refuse them.

## ADR-006: Spring Security resource server with a symmetric key

**Context.** The API needs stateless authentication. Writing a custom JWT filter is a common source of security bugs.

**Decision.** The app signs its own access tokens (HS256, 60 minutes) with `NimbusJwtEncoder` and validates them with Spring Security's OAuth2 resource server support. Roles travel as a claim mapped to authorities. No refresh tokens (the ClinicBook project already shows a full refresh-token design).

**Consequences.** Standard, well-tested validation code; the signing key comes from an environment variable and must be at least 256 bits. Switching to an external identity provider later only changes configuration.

**Verified by.** Tests for missing, expired, tampered and wrong-role tokens (step 2).
