# AgentGate

Agent infrastructure for an e-commerce site. This repository starts with the service layer. The order service is the first service.

Planned shape:

```
agents  ->  identity and execution  ->  order-service  ->  postgres
```

Agents decide what to do. Identity and execution authenticate the agent and call services. Services own the business data. Identity, execution, and the agents themselves are not in this repo yet. The order service records the caller in `X-Agent-Id` and does not check that header. Put the identity layer in front of it before exposing it beyond your machine.

## Run

Docker is the only host dependency. The image build downloads a JDK, Maven, and the Java libraries. PostgreSQL runs as a second container.

From the repository root:

```powershell
docker compose up --build
```

- API: http://localhost:8081/api/v1/orders
- Swagger UI: http://localhost:8081/swagger-ui.html
- Health: http://localhost:8081/actuator/health

`docker compose build` compiles the service and runs its tests inside the image. Nothing from this stack is installed on Windows.

Create an order:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8081/api/v1/orders `
  -Headers @{ "Idempotency-Key" = "demo-1"; "X-Agent-Id" = "agent-checkout" } `
  -ContentType "application/json" `
  -Body '{"customerId":"cust-1001","currency":"USD","lines":[{"sku":"SKU-TEE-BLK-M","quantity":2,"unitPrice":19.99}]}'
```

Sending the same `Idempotency-Key` again returns the original order. That is how an agent retry stays safe.

Stop the stack with `docker compose down`. `docker compose down -v` also deletes the database volume.

Open a SQL shell in the database container:

```powershell
docker compose exec postgres psql -U agentgate -d agentgate_orders
```

The database user and password are `agentgate`. They are for this local compose network only.

## Order lifecycle

`CREATED -> PAID -> FULFILLING -> SHIPPED -> DELIVERED`

`CREATED` and `PAID` can move to `CANCELLED`. Later states cannot. A return flow can be added when you need it.

| Call | Result |
| --- | --- |
| `POST /api/v1/orders` | Create. Send `Idempotency-Key` and `X-Agent-Id`. |
| `GET /api/v1/orders/{id}` | Fetch one order. |
| `GET /api/v1/orders?customerId=` | List orders. Omit `customerId` to list all. |
| `POST /api/v1/orders/{id}/confirm-payment` | `CREATED` to `PAID`. |
| `POST /api/v1/orders/{id}/start-fulfillment` | `PAID` to `FULFILLING`. |
| `POST /api/v1/orders/{id}/ship` | `FULFILLING` to `SHIPPED`. |
| `POST /api/v1/orders/{id}/deliver` | `SHIPPED` to `DELIVERED`. |
| `POST /api/v1/orders/{id}/cancel` | Cancel from `CREATED` or `PAID`. Body `{"reason":"..."}` is optional. |

## Layout

```
pom.xml                         Maven aggregator
Dockerfile                      shared image build; Compose passes the module and jar name
docker-compose.yml              order-service + Postgres, including port and database settings
services/order-service
  src/main/java/.../domain      order rules and status transitions
  src/main/java/.../service     use cases
  src/main/java/.../api         HTTP API
  src/main/java/.../persistence database access
```

Tests use an in-memory H2 database. The running service uses PostgreSQL. Flyway applies `services/order-service/src/main/resources/db/migration` on startup, and Hibernate only checks that the database matches the Java model.
