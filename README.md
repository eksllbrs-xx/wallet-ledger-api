# Wallet Ledger API

![CI](https://github.com/eksllbrs-xx/wallet-ledger-api/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-green)

A REST API for digital wallets (top-ups, transfers, withdrawals) built on a **double-entry ledger** with **Java 21**, **Spring Boot 4** and **PostgreSQL**. Every peso that leaves one account arrives in another, records are never edited or deleted, and the database itself refuses an entry that doesn't balance.

It runs entirely on free software: no bank, payment or SMS provider account is needed.

> **Project status: 🚧 in development (step 2 of 5).** Done: the Spring Boot skeleton (PostgreSQL, Flyway, health checks, ProblemDetails errors, OpenAPI docs, Docker, CI); sign-up and sign-in with JWTs; wallets with freeze / unfreeze and an audit trail. Next: the ledger itself (top-ups and transfers). See the [development plan](docs/architecture.md#7-development-plan).

## What works today

- **Sign-up and sign-in.** BCrypt password hashes; signed JWT access tokens (HS256, 60 minutes) checked by Spring Security's resource server. Emails are unique regardless of case, enforced by a unique index on `lower(email)`. A wrong password and an unknown email get the same answer. Sign-up and sign-in are rate-limited per client address (10 per minute by default, then `429` with `Retry-After`).
- **Wallets.** A customer can open up to 5 wallets, each backed by its own ledger account with a balance that PostgreSQL refuses to let go below zero. Customers see only their own wallets; another customer's wallet answers `404`, not `403`, so wallet ids can't be probed.
- **Freeze / unfreeze.** Admins can freeze a wallet with a reason; every change is recorded with who made it and when.
- **Race conditions covered by tests.** Ten simultaneous "open wallet" requests still create exactly five wallets, and six simultaneous freezes record exactly one change. Both rely on row locks (`SELECT … FOR UPDATE`); removing either lock makes its test fail.
- **Consistent errors.** Every error, including `401`/`403` from the security layer, is an RFC 9457 `application/problem+json` body; validation errors list each field's messages.

See the [API table](docs/architecture.md#6-api) for what's available now and what's planned.

## What it will demonstrate

| Problem | Approach | Design note |
|---|---|---|
| Rounding errors in money | Whole centavos in a `long`; strict parsing that rejects a third decimal instead of rounding | [ADR-001](docs/decisions.md#adr-001-money-as-whole-centavos-in-a-long) |
| Money created or lost by a bug | Signed double-entry postings that must sum to zero, checked by a deferred PostgreSQL trigger at commit | [ADR-002](docs/decisions.md#adr-002-signed-double-entry-postings), [ADR-005](docs/decisions.md#adr-005-invariants-in-the-database-as-well-as-in-java) |
| Two transfers spending the same balance | Row locks on every account involved, always taken in account-id order, so no deadlocks | [ADR-003](docs/decisions.md#adr-003-lock-accounts-in-id-order-inside-one-transaction) |
| A retried request moving money twice | `Idempotency-Key` stored in the same transaction as the movement | [ADR-004](docs/decisions.md#adr-004-idempotency-keys-stored-in-the-same-transaction-as-the-money-movement) |
| History quietly changed | Append-only entries and postings, enforced by triggers; mistakes are fixed by reversing entries | [ADR-005](docs/decisions.md#adr-005-invariants-in-the-database-as-well-as-in-java) |
| "Do the books balance?" | Daily reconciliation: every entry sums to zero, stored balances match postings, trial balance is zero | [requirements](docs/requirements.md) (FR-16) |

More: [requirements](docs/requirements.md) · [architecture, ERD and money flow](docs/architecture.md) · [design decisions](docs/decisions.md)

## Tech stack

| Layer | Technology |
|---|---|
| Language & framework | Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation, Actuator) |
| Security | Spring Security OAuth2 resource server (JWT), BCrypt |
| Database | PostgreSQL 18, Flyway migrations |
| API docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, AssertJ, Testcontainers (real PostgreSQL) |
| DevOps | Maven wrapper, Docker, Docker Compose, GitHub Actions |

## Getting started

### Option A: Docker Compose

Requires Docker.

```bash
git clone https://github.com/eksllbrs-xx/wallet-ledger-api.git
cd wallet-ledger-api
cp .env.example .env        # then set a real password and signing key in .env
docker compose up --build
```

- Readiness (checks PostgreSQL): http://localhost:8080/actuator/health/readiness
- Swagger UI: http://localhost:8080/swagger-ui.html

Try it from the command line:

```bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"a-long-password","fullName":"Ana Cruz"}'
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"a-long-password"}' | jq -r .accessToken)
curl -s -X POST localhost:8080/api/wallets -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Savings"}'
```

### Option B: run with the JDK

Requires Java 21 and a PostgreSQL database, for example:

```bash
docker run -d --name ledger-db -p 127.0.0.1:5432:5432 \
  -e POSTGRES_DB=ledger -e POSTGRES_USER=ledger -e POSTGRES_PASSWORD=<your password> postgres:18-alpine
```

```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/ledger
export SPRING_DATASOURCE_USERNAME=ledger
export SPRING_DATASOURCE_PASSWORD=<your password>
export LEDGER_JWT_SIGNING_KEY=$(openssl rand -base64 48)
./mvnw spring-boot:run
```

### Configuration

| Environment variable | Description |
|---|---|
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | PostgreSQL connection (required) |
| `POSTGRES_PASSWORD` | Database password used by Docker Compose (in `.env`) |
| `LEDGER_JWT_SIGNING_KEY` | Key that signs access tokens, at least 32 characters (required; the app refuses to start without it) |
| `LEDGER_SEED_ADMIN_EMAIL` / `_PASSWORD` | Optional: creates an admin account at start-up if it doesn't exist (password at least 12 characters) |

Secrets are never committed: `.env` is git-ignored and `.env.example` holds placeholders only.

## Running the tests

```bash
./mvnw verify
```

Integration tests start a disposable PostgreSQL 18 container through Testcontainers, so **Docker must be running**. Current suite: **63 tests** (the count includes each case of parameterized tests):

| Area | Tests | What they check |
|---|---|---|
| `Money` (unit) | 34 | Parsing that rejects bad input instead of rounding, formatting down to `Long.MIN_VALUE`, overflow-safe arithmetic |
| Auth (integration) | 12 | Sign-up/sign-in, case-insensitive unique emails under 8 simultaneous sign-ups, uniform failure message, bad/tampered/expired tokens, admin-only routes, rate limiting, signing-key validation |
| Wallets (integration) | 11 | Ownership, the 5-wallet limit under 10 simultaneous requests, freeze/unfreeze history, 6 simultaneous freezes, admin paging and filters |
| Schema and app (integration) | 6 | Database CHECK constraints and indexes, readiness, error format, public OpenAPI docs |

Token expiry and the rate-limit window are tested with an adjustable test clock, not by sleeping.

## License

[MIT](LICENSE) © 2026 Erika Llabres
