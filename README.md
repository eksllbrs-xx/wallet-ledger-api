# Wallet Ledger API

![CI](https://github.com/eksllbrs-xx/wallet-ledger-api/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-green)

A REST API for digital wallets (top-ups, transfers, withdrawals) built on a **double-entry ledger** with **Java 21**, **Spring Boot 4** and **PostgreSQL**. Every peso that leaves one account arrives in another, records are never edited or deleted, and the database itself refuses an entry that doesn't balance.

It runs entirely on free software: no bank, payment or SMS provider account is needed.

> **Project status: 🚧 in development (step 1 of 5).** Done: requirements, architecture and design decisions; the Spring Boot skeleton with PostgreSQL, Flyway, health checks, ProblemDetails errors, OpenAPI docs, Docker, Docker Compose and CI. Next: accounts, sign-in and wallets. See the [development plan](docs/architecture.md#7-development-plan).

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
cp .env.example .env        # then set a real password in .env
docker compose up --build
```

- Readiness (checks PostgreSQL): http://localhost:8080/actuator/health/readiness
- Swagger UI: http://localhost:8080/swagger-ui.html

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
./mvnw spring-boot:run
```

### Configuration

| Environment variable | Description |
|---|---|
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | PostgreSQL connection (required) |
| `POSTGRES_PASSWORD` | Database password used by Docker Compose (in `.env`) |

Secrets are never committed: `.env` is git-ignored and `.env.example` holds placeholders only.

## Running the tests

```bash
./mvnw verify
```

Integration tests start a disposable PostgreSQL 18 container through Testcontainers, so **Docker must be running**. Current suite: **3 tests** (readiness with the database check, ProblemDetails for unknown routes, the OpenAPI document).

## License

[MIT](LICENSE) © 2026 Erika Llabres
