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
- [ ] **Stage 2**: transfer-service (idempotent transfers, outbox, Kafka events)
- [ ] **Stage 3**: notification-service (Kafka consumer)
- [ ] **Stage 4**: API gateway + Keycloak security
- [ ] **Stage 5**: Angular front end
- [ ] **Stage 6**: Docker images, GitHub Actions CI, Prometheus/Grafana
- [ ] **Stage 7**: Kubernetes deployment (k3d locally, then a free cloud VM)

## Run locally

Requirements: Java 21, Maven 3.9+, Docker Desktop.

```bash
# 1. Start PostgreSQL
docker compose up -d

# 2. Run the tests
mvn test

# 3. Start the account service
mvn -pl account-service spring-boot:run
```

Then open the API docs: http://localhost:8081/swagger-ui.html

### Try it

```bash
# Open an account
curl -X POST http://localhost:8081/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerId": "user-1", "ownerName": "Oussama Sina"}'

# Top it up (replace ACCOUNT_ID)
curl -X POST http://localhost:8081/api/v1/accounts/ACCOUNT_ID/deposits \
  -H "Content-Type: application/json" \
  -d '{"amount": 250.00}'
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

Errors use the RFC 7807 `application/problem+json` format: 400 validation, 404 unknown account,
409 frozen account or concurrent update, 422 insufficient funds.
