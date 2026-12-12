# E-Wallet Platform

A microservices e-wallet: users open wallet accounts, top them up, send money to each other
and get notified. Built with Java 21, Spring Boot, Angular, Kafka and Keycloak, deployed on Kubernetes.

> Work in progress, built stage by stage (see the roadmap below).

## Architecture (target)

```
            Angular SPA
                 |
         Spring Cloud Gateway  <---- Keycloak (OAuth2 / JWT)
          /         |        \
 account-service  transfer-service  notification-service
   (PostgreSQL)    (PostgreSQL)          ^
                        |                |
                        +---- Kafka -----+
```

- **account-service**: wallet accounts and balances, optimistic locking, no overdraft.
- **transfer-service**: money transfers with idempotency keys and a transactional outbox.
- **notification-service**: consumes transfer events from Kafka.
- Each service owns its own database.

## Roadmap

- [x] **Stage 1**: account-service (REST API, validation, Flyway, error handling, tests)
- [x] **Stage 2**: transfer-service (idempotent transfers, outbox, Kafka events)
- [x] **Stage 3**: notification-service (Kafka consumer)
- [ ] **Stage 4**: API gateway + Keycloak security
- [ ] **Stage 5**: Angular front end
- [ ] **Stage 6**: Docker images, GitHub Actions CI, Prometheus/Grafana
- [ ] **Stage 7**: Kubernetes deployment (k3d locally, then a free cloud VM)

## Run locally

Requirements: Java 21, Maven 3.9+, Docker Desktop.

```bash
# 1. Start PostgreSQL and Kafka
docker compose up -d

# 2. Run the tests (the integration tests start their own PostgreSQL/Kafka with Testcontainers)
mvn test

# 3. Start the services, each in its own terminal
mvn -pl account-service spring-boot:run       # http://localhost:8081
mvn -pl transfer-service spring-boot:run      # http://localhost:8082
mvn -pl notification-service spring-boot:run  # http://localhost:8083
```

API docs: `/swagger-ui.html` on each port.

> The databases are created by `infra/postgres/init.sql` the first time the PostgreSQL volume
> starts. If your volume is older than a service, create its database by hand, for example:
> `docker exec ewallet-postgres psql -U ewallet -c "CREATE DATABASE notification_db;"`

### Try it

```bash
# Open two accounts (note the "id" of each)
curl -X POST http://localhost:8081/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerId": "user-1", "ownerName": "Oussama Sina"}'
curl -X POST http://localhost:8081/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerId": "user-2", "ownerName": "Sara Amrani"}'

# Top up the first one
curl -X POST http://localhost:8081/api/v1/accounts/ACCOUNT_1/deposits \
  -H "Content-Type: application/json" \
  -d '{"amount": 250.00}'

# Send 40 MAD. Run it twice: the second call returns the same transfer, money moves once.
curl -X POST http://localhost:8082/api/v1/transfers \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: my-first-transfer" \
  -d '{"sourceAccountId": "ACCOUNT_1", "targetAccountId": "ACCOUNT_2", "amount": 40.00}'

# See the notifications of each account
curl "http://localhost:8083/api/v1/notifications?accountId=ACCOUNT_2"

# Watch the events published to Kafka
docker exec ewallet-kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic transfer-events --from-beginning
```

## account-service API

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/accounts` | Open an account (currency defaults to MAD) |
| GET | `/api/v1/accounts/{id}` | Get an account |
| GET | `/api/v1/accounts?ownerId=` | List a user's accounts |
| POST | `/api/v1/accounts/{id}/deposits` | Top up an account |
| POST | `/api/v1/accounts/{id}/freeze` | Freeze an account |
| POST | `/api/v1/accounts/{id}/activate` | Reactivate an account |
| POST | `/internal/v1/transfer-postings` | Internal, for transfer-service: debit + credit in one transaction |

## transfer-service API

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/transfers` | Send money. Requires an `Idempotency-Key` header. 201 new, 200 replay |
| GET | `/api/v1/transfers/{id}` | Get a transfer |
| GET | `/api/v1/transfers?accountId=` | Transfers sent or received by an account, newest first |

A transfer ends `COMPLETED`, or `FAILED` with a reason (insufficient funds, frozen account...).
It stays `PENDING` only while account-service is unreachable, and a background job finishes it.

Errors use the RFC 7807 `application/problem+json` format in both services: 400 validation,
404 not found, 409 frozen account or concurrent update, 422 insufficient funds or reused idempotency key.

## notification-service API

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/notifications?accountId=` | The 50 latest notifications of an account, newest first |

It consumes `transfer-events`: a completed transfer notifies the sender and the receiver,
a failed one notifies the sender with the reason.

## How a transfer stays correct

- **Idempotency key**: the client sends an `Idempotency-Key` header. It is a unique column in
  `transfers`, so a retried request (timeout, double click) returns the original transfer instead
  of creating a second one. The same key with a different body is rejected with 422.
- **Atomic debit + credit**: account-service applies both sides in one local transaction and
  records the `transferId` in `transfer_postings`. Posting the same transfer again is a no-op,
  so transfer-service can safely retry after a timeout.
- **No overdraft under concurrency**: both accounts are locked with `SELECT ... FOR UPDATE`,
  always in the same order (by id) to avoid deadlocks. An integration test fires 10 concurrent
  transfers of 30 MAD at a 100 MAD balance: exactly 3 succeed.
- **Transactional outbox**: the transfer's outcome and its event are saved in the same
  transaction; a scheduled publisher sends pending events to the `transfer-events` Kafka topic and
  marks them sent. If Kafka is down, events wait in the table: none are lost. Delivery is
  at-least-once, so consumers deduplicate on `eventId`.
- **No transaction across the network**: the HTTP call to account-service happens between two
  short database transactions, never inside one.
- **Idempotent consumer**: notification-service saves the notifications and the event's `eventId`
  (in `processed_events`) in one transaction, and the Kafka offset is committed only after that.
  A redelivered event is recognised and skipped, so nobody is notified twice.
- **Retries and dead-letter topic**: an event that fails is retried 3 times, 1 second apart, then
  sent to `transfer-events.DLT` so it does not block the events behind it. Malformed events go
  there directly, since retrying cannot fix them.
