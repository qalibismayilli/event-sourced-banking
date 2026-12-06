# Event-Sourced Banking

A small banking simulation that shows how account state can be rebuilt from a Kafka event log using **snapshots and offset-based replay**. Events are published reliably with the **Transactional Outbox** pattern.

> Portfolio project, simplified on purpose.

## Architecture

```mermaid
flowchart LR
    C[Client] --> G[Gateway :1210]
    G --> T[Transaction Service]
    G --> A[Account Service]
    G --> R[Replay Service]
    T -- outbox --> K[(Kafka<br/>transaction-executed-events-topic)]
    A -- outbox --> K2[(Kafka<br/>account-* topics)]
    K --> A
    K --> R
    K --> N[Notification Service]
    K2 --> N
```

| Service | Role |
|---|---|
| **Transaction Service** | Handles deposit, withdraw and transfer requests; publishes `TransactionExecutedEvent` via an outbox. |
| **Account Service** | Maintains account balances from transaction events; publishes account lifecycle events (created, frozen, closed) via its own outbox. |
| **Replay Service** | Takes snapshots and reconstructs an account's balance at a given point in time. |
| **Notification Service** | Consumes domain events and simulates notifications (logging). |
| **Gateway** | Single entry point, routes through Consul. |
| **Shared Events** | Event contracts shared by all services. |

**Stack:** Java 17, Spring Boot 4, Spring Cloud (Gateway, Consul), Kafka 3-node KRaft cluster, PostgreSQL, Gradle, Docker Compose.

## How replay works

1. Find the latest snapshot taken before the requested time.
2. Read the snapshot's partition starting from `snapshotOffset + 1`.
3. Apply the account's events up to the requested time and return the balance.

With no snapshot, all partitions are read from the beginning.

## Design decisions

- **Partition key = `accountId`.** All events of one account land in the same partition, so their order is preserved.
- **Offset-based snapshots.** A snapshot at offset *N* includes event *N*; replay resumes at *N + 1*. A new snapshot is taken once the partition has advanced at least 100 offsets since the account's last one. Offsets give a strict order within a partition, while timestamps can drift because of outbox delays and retries.
- **Outbox, at-least-once delivery.** The entity and its outbox message are saved in one database transaction. Pending messages are claimed with `FOR UPDATE SKIP LOCKED`, so several instances can run safely.

  ```
  DB transaction:
    save entity + save OutboxMessage (PENDING)

  Scheduler (every 5s):
    fetch PENDING (FOR UPDATE SKIP LOCKED) -> publish to Kafka -> mark COMPLETED
    on failure: retry up to 3 times -> mark FAILED

  Scheduler (every 10 min):
    retry FAILED up to 10 more times -> mark CANCELLED
  ```

- **Producer durability.** `acks=all`, `min.insync.replicas=2`, 3 partitions and 3 replicas per topic. Idempotence only covers the producer's own retries, not a message the outbox publishes twice.

## Running locally

1. `docker compose up -d` (Consul, PostgreSQL, 3 Kafka brokers).
2. Create the databases `account_db`, `transaction_db`, `replay_db`.
3. Start Account, Transaction, Replay, Notification services and the Gateway (IDE or `./gradlew bootRun`).

Gateway endpoints (port `1210`):

| Method | Path |
|---|---|
| POST | `/api/v1/account/create` |
| GET | `/api/v1/account/{accountId}` |
| PATCH | `/api/v1/account/{accountId}/freeze` · `/close` |
| POST | `/api/v1/transactions/deposit` · `/withdraw` · `/transfer` |
| POST | `/api/v1/replay/replay-at` |