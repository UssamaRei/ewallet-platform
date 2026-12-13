# E-Wallet Platform

A microservices e-wallet: users open wallet accounts, top them up, send money to each other
and get notified. Built with Java 21, Spring Boot, Angular, Kafka and Keycloak, deployed on Kubernetes.

> Work in progress, built stage by stage (see the roadmap below).

| My accounts | Transfers |
|---|---|
| ![Accounts page](docs/screenshots/accounts.jpg) | ![Transfers page](docs/screenshots/transfers.jpg) |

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
- [x] **Stage 4**: API gateway + Keycloak security
- [x] **Stage 5**: Angular front end
- [ ] **Stage 6**: Docker images, GitHub Actions CI, Prometheus/Grafana
- [ ] **Stage 7**: Kubernetes deployment (k3d locally, then a free cloud VM)

## Run locally

Requirements: Java 21, Maven 3.9+, Docker Desktop, Node.js 22.12+.

```bash
# 1. Start PostgreSQL, Kafka and Keycloak (Keycloak takes ~30 s to start)
docker compose up -d

# 2. Run the tests (the integration tests start their own PostgreSQL/Kafka with Testcontainers)
mvn test

# 3. Start the services and the gateway, each in its own terminal
mvn -pl account-service spring-boot:run       # http://localhost:8081
mvn -pl transfer-service spring-boot:run      # http://localhost:8082
mvn -pl notification-service spring-boot:run  # http://localhost:8083
mvn -pl gateway spring-boot:run               # http://localhost:8080  <- the only public entry point

# 4. Start the web app
cd frontend
npm ci
npm start                                     # http://localhost:4200
```

Open http://localhost:4200, click **Sign in** and log in as a demo user below.

API docs: `/swagger-ui.html` on each service port. Keycloak admin console: http://localhost:8180
(admin / admin).

> The databases are created by `infra/postgres/init.sql` the first time the PostgreSQL volume
> starts. If your volume is older than a service, create its database by hand, for example:
> `docker exec ewallet-postgres psql -U ewallet -c "CREATE DATABASE notification_db;"`

### Demo users (local development only)

| User | Password | Roles |
|---|---|---|
| `oussama` | `demo123` | user |
| `sara` | `demo123` | user |
| `backoffice` | `demo123` | user, admin |

They are imported from `infra/keycloak/ewallet-realm.json`, with the `ewallet-web` client
(the Angular app) and the `transfer-service` client (service-to-service calls).

### Try it with curl

Every call goes through the gateway with a Keycloak access token.

```bash
# Log in (the password grant is enabled for local testing only; the web app will use the login page)
TOKEN=$(curl -s -X POST http://localhost:8180/realms/ewallet/protocol/openid-connect/token \
  -d grant_type=password -d client_id=ewallet-web -d username=oussama -d password=demo123 \
  | python -c "import sys, json; print(json.load(sys.stdin)['access_token'])")

# Open an account: the owner is the logged-in user (note the "id")
curl -X POST http://localhost:8080/api/v1/accounts -H "Authorization: Bearer $TOKEN"

# Top it up
curl -X POST http://localhost:8080/api/v1/accounts/ACCOUNT_1/deposits \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d '{"amount": 250.00}'

# Send 40 MAD to another user's account. Run it twice: same transfer, money moves once.
curl -X POST http://localhost:8080/api/v1/transfers \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -H "Idempotency-Key: my-first-transfer" \
  -d '{"sourceAccountId": "ACCOUNT_1", "targetAccountId": "ACCOUNT_2", "amount": 40.00}'

# My transfers and my notifications
curl http://localhost:8080/api/v1/transfers -H "Authorization: Bearer $TOKEN"
curl http://localhost:8080/api/v1/notifications -H "Authorization: Bearer $TOKEN"

# Watch the events published to Kafka
docker exec ewallet-kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic transfer-events --from-beginning
```

## account-service API

| Method | Path | Who | Description |
|---|---|---|---|
| POST | `/api/v1/accounts` | user | Open an account for yourself (optional body `{"currency": "MAD"}`) |
| GET | `/api/v1/accounts/{id}` | owner, admin | Get an account |
| GET | `/api/v1/accounts` | user | Your accounts. Admins may add `?ownerId=` |
| POST | `/api/v1/accounts/{id}/deposits` | owner, admin | Top up an account |
| POST | `/api/v1/accounts/{id}/freeze` | owner, admin | Freeze an account |
| POST | `/api/v1/accounts/{id}/activate` | admin | Reactivate an account |
| POST | `/internal/v1/transfer-postings` | transfer-service | Debit + credit in one transaction (not routed by the gateway) |

## transfer-service API

| Method | Path | Who | Description |
|---|---|---|---|
| POST | `/api/v1/transfers` | owner of the source account | Send money. Requires an `Idempotency-Key` header. 201 new, 200 replay |
| GET | `/api/v1/transfers/{id}` | sender, receiver, admin | Get a transfer (404 for anyone else) |
| GET | `/api/v1/transfers` | user | Your transfers, sent or received, newest first |

A transfer ends `COMPLETED`, or `FAILED` with a reason (insufficient funds, frozen account, not
your account...). It stays `PENDING` only while account-service is unreachable, and a background
job finishes it.

Errors use the RFC 7807 `application/problem+json` format: 400 validation, 401 missing or invalid
token, 403 not allowed, 404 not found, 409 frozen account or concurrent update, 422 insufficient
funds or reused idempotency key.

## notification-service API

| Method | Path | Who | Description |
|---|---|---|---|
| GET | `/api/v1/notifications` | user | Your 50 latest notifications, newest first |

It consumes `transfer-events`: a completed transfer notifies the sender and the receiver,
a failed one notifies the sender with the reason.

## Front end (Angular)

`frontend/` is an Angular 21 single-page app: standalone components, signals, reactive forms,
lazy-loaded pages and no UI library (plain SCSS).

- **Login**: the `keycloak-js` adapter runs the OpenID Connect authorization code flow with PKCE.
  The password is typed on Keycloak's page, never in the app. At startup a quick redirect to
  Keycloak (`check-sso`) restores an existing session without asking to log in again.
- **Calls**: an HTTP interceptor refreshes the access token when it is about to expire and adds
  it to requests to the gateway, and only to the gateway, so the token never leaks to another host.
  A route guard sends visitors to the login page, then back to the page they wanted.
- **Pages**: accounts (open, top up, freeze, copy the ID to receive money; reactivate for admins),
  transfers (send money, history of sent and received transfers) and notifications.
- **Idempotency in the UI**: the send form creates an `Idempotency-Key` for each transfer. It is
  kept if the same transfer is submitted again (after a timeout, for example), so the retry cannot
  pay twice, and renewed as soon as the amount or the receiver changes.
- **Errors**: the RFC 7807 `detail` of the services is shown to the user.

```bash
cd frontend
npm test          # unit tests (Vitest)
npm run build     # production build in dist/
```

## Security

- **Keycloak** issues the access tokens (OAuth2 / OpenID Connect, signed JWTs). Users log in on
  Keycloak, never on the services, which never see a password.
- **Gateway** (Spring Cloud Gateway, port 8080): the single public entry point. It rejects requests
  without a valid token, routes the public APIs, does not route `/internal/**`, and handles CORS
  for the web app.
- **Each service is a resource server**: it checks the token again (defense in depth, in case
  something bypasses the gateway) and maps Keycloak's realm roles (`realm_access.roles`) to Spring
  roles. URL rules are in each `SecurityConfig`; ownership rules (your accounts, your transfers)
  are in the service layer.
- **Service to service**: transfer-service calls account-service with its *own* token, obtained
  with the OAuth2 client credentials grant. Only that token has the `transfer-poster` role required
  by `/internal/**`; the user's id is passed along and account-service checks that the user owns
  the source account.
- **Idempotency keys are per user**: the unique constraint is on (user, key), so users cannot
  collide with or replay each other's requests.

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
