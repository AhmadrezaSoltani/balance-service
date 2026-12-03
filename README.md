# Balance Service — Java 21 / Spring Boot Challenge

## Project Overview

A production-quality Java 21 / Spring Boot application implementing a Balance Service with PostgreSQL, featuring:

- **Thread-safe atomic transfers** with pessimistic row-level locking
- **Insert-first idempotency** via `INSERT ... ON CONFLICT DO NOTHING`
- **Deterministic sequential account locking** (claim-before-lock ordering)
- **Full data integrity** with CHECK constraints and atomic rollback
- **REST API** for credits, debits, transfers, and balance queries

## Technology Stack

- **Java 21** (OpenJDK Microsoft build)
- **Spring Boot 3.5.4**
- **Maven** for build/dependency management
- **PostgreSQL 16** (via Testcontainers in tests, Docker for local development)
- **Spring Data JPA** with Hibernate
- **Flyway** for database migration
- **Jakarta Bean Validation** for input handling
- **Testcontainers** for integration testing with real PostgreSQL
- **JUnit 5** + **Mockito** for unit tests
- **No Lombok, MapStruct, Redis, Kafka** or other unnecessary layers

## Monetary Convention

- All amounts and balances are expressed in **Iranian Rial (IRR)** internally and via the REST API.
- Represented as Java `long` and PostgreSQL `BIGINT`; never `BigDecimal` or floating-point types.
- Amounts must be positive (`> 0`); validation rejects zero or negative values at the controller layer and in the domain
  layer.
- The backend performs **no automatic conversion** between Rial and Toman; any such conversion must happen exclusively
  in the presentation/ui layer outside of financial calculation logic.
- `Math.addExact()` is used for balance addition to guard against `long` overflow; `ArithmeticException` is caught and
  re-thrown as `BalanceOverflowException`.
- All financial calculations use pure integer arithmetic; the database schema enforces `balance >= 0` and `amount > 0`
  CHECK constraints.
- API request/response bodies express monetary amounts in Rial. The existing API contract (string identifiers `acc-1`,
  `tx-100`, `BIGINT` PKs and amounts) is unchanged.

## Project Structure

```
mofidchallenge/
├── PHASE1_TECHNICAL_DESIGN.md
├── README.md
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── postman/
│   └── Balance-Service.postman_collection.json
├── src/
│   ├── main/
│   │   ├── dockerfiles/Dockerfile
│   │   ├── java/ir/mofid/balance/
│   │   │   ├── BalanceApplication.java
│   │   │   ├── account/
│   │   │   │   ├── domain/            (Account, AccountRepository)
│   │   │   │   ├── application/       (AccountApplicationService)
│   │   │   │   ├── infrastructure/persistence/ (AccountJpaRepository, AccountRepositoryAdapter)
│   │   │   │   └── presentation/      (AccountController, AccountRequest/Response, BalanceResponse)
│   │   │   ├── balance/
│   │   │   │   ├── application/       (BalanceApplicationService — core orchestration)
│   │   │   │   └── presentation/      (BalanceController, Credit/Debit/Transfer requests & responses)
│   │   │   ├── transaction/
│   │   │   │   ├── domain/            (TransactionType, BalanceTransaction, StoredTransaction, BalanceTransactionRepository)
│   │   │   │   └── infrastructure/persistence/ (BalanceTransactionJpaRepository, BalanceTransactionRepositoryAdapter)
│   │   │   └── shared/exception/      (exceptions + ApiExceptionHandler + ErrorResponse)
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/migration/V1__init.sql
│   └── test/java/ir/mofid/balance/
│       ├── AbstractPostgresIntegrationTest.java   (Testcontainers base class)
│       ├── FinancialOperationsIntegrationTest.java (12 integration tests)
│       ├── ConcurrencyIntegrationTest.java         (8 concurrency tests)
│       ├── account/domain/AccountTest.java                 (7 unit tests)
│       ├── balance/application/BalanceApplicationServiceTest.java (8 unit tests)
│       └── transaction/domain/StoredTransactionTest.java   (4 unit tests)
```

## API Documentation

### Endpoints

| Method | Endpoint                        | Description                                           |
|--------|---------------------------------|-------------------------------------------------------|
| `POST` | `/api/v1/accounts`              | Create account (201)                                  |
| `GET`  | `/api/v1/accounts/{id}/balance` | Get current balance (200)                             |
| `POST` | `/api/v1/accounts/{id}/credit`  | Credit account (200, `applied`=true/false)            |
| `POST` | `/api/v1/accounts/{id}/debit`   | Debit account (200, `applied`=true/false)             |
| `POST` | `/api/v1/transfers`             | Transfer between accounts (200, `applied`=true/false) |

### Request/Response DTOs (records)

- `AccountRequest` (`accountId`)
- `AccountResponse` (`accountId`, `balance`)
- `BalanceResponse` (`accountId`, `balance`)
- `CreditRequest` (`transactionId`, `amount` @Positive)
- `CreditResponse` (`transactionId`, `accountId`, `resultingBalance`, `applied`)
- `DebitRequest` / `DebitResponse` (same shape as credit)
- `TransferRequest` (`transactionId`, `sourceAccountId`, `destinationAccountId`, `amount` @Positive)
- `TransferResponse` (`transactionId`, `sourceResultingBalance`, `destinationResultingBalance`, `applied`)

### Error Codes (via `@RestControllerAdvice`)

Error body shape: `{"status": <int>, "code": "...", "message": "...", "timestamp": "<ISO-8601 instant>"}`

| Status | Code                             | Meaning                                                                            |
|--------|----------------------------------|------------------------------------------------------------------------------------|
| 400    | `VALIDATION_FAILED`              | Bean Validation failure, malformed body, amount ≤ 0, same-account/invalid transfer |
| 404    | `ACCOUNT_NOT_FOUND`              | Account does not exist                                                             |
| 409    | `ACCOUNT_ALREADY_EXISTS`         | Duplicate `account_id`                                                             |
| 409    | `INSUFFICIENT_BALANCE`           | Debit/transfer exceeds available balance                                           |
| 409    | `BALANCE_OVERFLOW`               | Credit would exceed `Long.MAX_VALUE`                                               |
| 409    | `DUPLICATE_TRANSACTION_CONFLICT` | Same `transactionId` with different payload/type/accounts                          |

### API Examples

```bash
# Create account
curl -X POST http://localhost:8080/api/v1/accounts -H "Content-Type: application/json" -d '{"accountId":"acc-1"}'
# → 201 {"accountId":"acc-1","balance":0}

# Credit 500
curl -X POST http://localhost:8080/api/v1/accounts/acc-1/credit -H "Content-Type: application/json" -d '{"transactionId":"tx-1","amount":500}'
# → 200 {"transactionId":"tx-1","accountId":"acc-1","resultingBalance":500,"applied":true}

# Duplicate credit (idempotent)
curl -X POST http://localhost:8080/api/v1/accounts/acc-1/credit -H "Content-Type: application/json" -d '{"transactionId":"tx-1","amount":500}'
# → 200 {"transactionId":"tx-1","accountId":"acc-1","resultingBalance":500,"applied":false}

# Transfer 200 from acc-1 to acc-2
curl -X POST http://localhost:8080/api/v1/transfers -H "Content-Type: application/json" -d '{"transactionId":"tx-t1","sourceAccountId":"acc-1","destinationAccountId":"acc-2","amount":200}'
# → 200 {"transactionId":"tx-t1","sourceResultingBalance":300,"destinationResultingBalance":200,"applied":true}

# Check balance
curl http://localhost:8080/api/v1/accounts/acc-1/balance
# → 200 {"accountId":"acc-1","balance":300}
```

## Idempotency

Every credit, debit and transfer carries a client-supplied `transactionId` that is made unique by a database index:

- **Claim before lock** — the operation first executes `INSERT ... ON CONFLICT DO NOTHING` on `balance_transactions`;
  the unique `transaction_id` index makes claiming atomic *before* any account row is locked.
- **Identical payload → replay** — if the claim conflicts, the committed row is read back with a native `SELECT`. When
  type, accounts and amount match, the originally stored `resulting_source_balance` / `resulting_destination_balance`
  are returned with `applied=false` (HTTP 200). No account row is locked or mutated again.
- **Different payload → 409** — the same `transactionId` with a different amount, type or account pair returns HTTP 409
  `DUPLICATE_TRANSACTION_CONFLICT`.
- **Failures leave no claim** — validation and business-rule failures roll back the entire transaction *including the
  claim row*. A failed transfer (e.g. insufficient balance) persists nothing, so the same `transactionId` can be retried
  later.
- **Results are recorded before commit** — the resulting balances are written onto the claim row, guarded by the
  `chk_bt_result_shape` CHECK constraint (transient both-NULL insert-first state or final per-type shape).

## Concurrency Strategy

- **Pessimistic `SELECT ... FOR UPDATE`** via `@Lock(PESSIMISTIC_WRITE)`
- **Deterministic lock ordering**: accounts always locked one at a time in lexicographic ID order, preventing deadlocks
  in opposite-direction transfers
- **Claim-before-lock**: transaction ID claimed via `INSERT ... ON CONFLICT DO NOTHING` *before* any account row is
  locked
- **Idempotency**: duplicate payload → replay original result (`applied=false`); different payload → 409 conflict
- **Connection pool**: HikariCP `maximum-pool-size=32` (matches the 32-worker concurrency test pool)
- **No in-memory deduplication**, no `synchronized`, no `ConcurrentHashMap`-based locks

## Database Schema (Flyway V1__init.sql)

Key features preserved from the design:

- `accounts` table: `account_id` UNIQUE, `balance >= 0` CHECK
- `balance_transactions` table: `transaction_id` UNIQUE, `amount > 0`,
  `transaction_type IN ('CREDIT','DEBIT','TRANSFER')`
- **`chk_bt_result_shape`**: permits transient both-NULL insert-first state OR final per-type shape (no status
  column/trigger/extra table)
- `resulting_source_balance` / `resulting_destination_balance`: NULL on claim, written before commit

## Testing

39 tests across 5 suites:

| Suite                                | Type           | Tests | Focus                                                                                       |
|--------------------------------------|----------------|-------|---------------------------------------------------------------------------------------------|
| `AccountTest`                        | unit           | 7     | credit/debit rules, zero/negative rejection, overflow, never-negative                       |
| `StoredTransactionTest`              | unit           | 4     | `samePayload()` matching for CREDIT/DEBIT/TRANSFER                                          |
| `BalanceApplicationServiceTest`      | unit (Mockito) | 8     | claim-before-lock ordering, duplicate replay/conflict, sorted lock order, rollback paths    |
| `FinancialOperationsIntegrationTest` | integration    | 12    | HTTP flows, idempotency, rollback, constraints, error codes                                 |
| `ConcurrencyIntegrationTest`         | concurrency    | 8     | 32 parallel workers, ≥1,000 ops, `CyclicBarrier` start gate (no sleeps), money conservation |

Integration and concurrency tests run against a real PostgreSQL 16 container via Testcontainers with a `@BeforeEach`
database cleanup, a bounded HikariCP pool of 32 connections, and fixed thread pools with barrier-synchronized start
gates (no `Thread.sleep`). Each integration test class uses its own container; the cached Spring context is evicted
after every class (`@DirtiesContext`), so the entire suite passes in a single build invocation.

```bash

# Unit tests only (no Docker needed)
mvn test -Dtest='AccountTest,BalanceApplicationServiceTest,StoredTransactionTest'

# Individual integration suites (require Docker/Testcontainers)
mvn test -Dtest='FinancialOperationsIntegrationTest'
mvn test -Dtest='ConcurrencyIntegrationTest'

# Full build with all tests — verified: 39/39 tests pass
mvn clean verify
```

## Postman

An importable **Collection v2.1** is provided at [
`postman/Balance-Service.postman_collection.json`](postman/Balance-Service.postman_collection.json).

**Import steps:**

1. Open Postman → **Import** (or `Ctrl+O` / `Cmd+O`)
2. Choose **Files** and select `postman/Balance-Service.postman_collection.json` (or drag & drop the file)
3. The **Balance Service** collection appears with two folders: **Accounts** and **Balance Operations**

**Collection variables** (collection → *Variables* tab):

| Variable               | Example value           | Purpose                                                |
|------------------------|-------------------------|--------------------------------------------------------|
| `baseUrl`              | `http://localhost:8080` | Service base URL                                       |
| `accountId`            | `acc-1`                 | Account used by single-account operations              |
| `sourceAccountId`      | `acc-1`                 | Transfer source account                                |
| `destinationAccountId` | `acc-2`                 | Transfer destination account                           |
| `transactionId`        | `tx-1`                  | Idempotency key — change it to start a fresh operation |

Every request includes test scripts that assert the expected status code, and key requests capture response values (e.g.
creating an account stores its ID for later requests). The collection covers:

- **Happy paths** — create account, balance query, credit, debit, transfer
- **Idempotency** — replaying the same `transactionId` with an unchanged payload returns `applied: false` with the
  original resulting balance; reusing it with a different amount returns 409 `DUPLICATE_TRANSACTION_CONFLICT`
- **Error scenarios** — 404 unknown account, 400 validation failure (amount ≤ 0 / same-account transfer), 409
  insufficient balance, 409 duplicate account

Suggested order: run **Accounts** folder first (creates accounts), then **Balance Operations**.

## Local Development & Docker

### Prerequisites

- JDK 21, Maven 3.9+, Docker (for PostgreSQL/Testcontainers)

### Run locally

```bash
# 1. Start PostgreSQL (or: docker compose up -d postgres)
docker run -d --name balance-postgres -p 5432:5432 -e POSTGRES_DB=balance -e POSTGRES_USER=balance -e POSTGRES_PASSWORD=balance postgres:16

# 2. Build and run (Flyway migrates automatically on startup)
mvn spring-boot:run

# 3. Test with the curl examples above, or import the Postman collection
```

### Run with Docker Compose

```bash
# Build and start (image mofid/balance-service + PostgreSQL)
docker compose up -d --build

# View logs
docker compose logs -f balance-service

# Stop
docker compose down

# Stop and delete database data
docker compose down -v
```

The API is available at `http://localhost:8080`. Database connection settings are provided via the `DB_URL`,
`DB_USERNAME` and `DB_PASSWORD` environment variables (see `docker-compose.yml` and
`src/main/resources/application.yml`).

## Design Decisions & Limitations

### Design decisions

1. **Account as both domain model and JPA entity** — intentional trade-off; no separate persistence entity/mapper
2. **INSERT ... ON CONFLICT DO NOTHING** for first-time claim, with NULL resulting balances written before commit
3. **`chk_bt_result_shape` constraint**: allows transient both-NULL state (insert-first) and final per-type shape; no status lifecycle, triggers, or extra tables
4. **Deterministic sequential locking** (sorted account IDs) — prevents deadlocks for opposite-direction transfers; does
   NOT claim a blanket deadlock-proof protocol for all patterns
5. **No Redis/Kafka/distributed locks/CQRS/event sourcing** — kept strictly within the challenge scope
6. **Integer minor units for monetary values** — `BIGINT` in PostgreSQL, `long` in Java; `Math.addExact()` for overflow-safe addition
7. **Records for DTOs** — immutable, minimal ceremony
8. **Constructor injection** throughout; no Lombok
9. **`Account` entity uses `Instant` for `created_at`** with app-side `Instant.now()`; no `@PrePersist`
10. **`BigDecimal` not used** — contract specifies `BIGINT`/`long` for amounts/balances; no decimal contract exists

### Limitations

- Deadlock prevention is guaranteed only under the claimed protocol (sorted locking + claim-before-lock for
  opposite-direction transfers). Other concurrency patterns may still deadlock.
- `BigDecimal` not supported; all amounts are integral IRR units.
- No Redis/Kafka/distributed infrastructure; all correctness relies on PostgreSQL row-level locking and atomic transactions.
- No embedded H2 support — H2 does not replicate PostgreSQL `SELECT FOR UPDATE` or `ON CONFLICT` semantics, so real
  PostgreSQL is required for all tests (Testcontainers pulls `postgres:16`).
