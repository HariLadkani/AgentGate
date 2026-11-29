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

The product service runs on port 8082 with the same `/swagger-ui.html` and `/actuator/health` paths.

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
docker compose exec postgres psql -U agentgate -d orders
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

## Products

The product service owns each product's SKU, price, status, and stock. Every product has exactly one inventory row, and stock cannot go below zero. Products are deactivated instead of deleted, because past orders still reference their SKU.

| Call | Result |
| --- | --- |
| `POST /api/v1/products` | Create. Body: `sku`, `name`, `price`, `currency`, optional `description`, `initialQuantity`, and `imageUrl`. |
| `GET /api/v1/products/{sku}` | Fetch one product with `quantityOnHand`. |
| `GET /api/v1/products?status=` | List products. `status` is `ACTIVE` or `INACTIVE`. |
| `PUT /api/v1/products/{sku}/price` | Change the price. Body `{"price": 9.50}`. |
| `PUT /api/v1/products/{sku}/image` | Set the photo link with `{"imageUrl": "https://..."}`, or remove it with `{"imageUrl": null}`. |
| `POST /api/v1/products/{sku}/activate` | Make the product available. |
| `POST /api/v1/products/{sku}/deactivate` | Stop selling it. |
| `POST /api/v1/products/{sku}/inventory/adjustments` | Body `{"delta": 5}` adds stock, `{"delta": -2}` removes it. Returns 409 if stock would go below zero. |

The order service does not call the product service yet. Orders still accept the caller's SKU and price.

## Layout

```
pom.xml                         Maven aggregator
Dockerfile                      shared image build; Compose passes the module and jar name
docker-compose.yml              services + Postgres, including port and database settings
docker/postgres/init            creates one database per service on a fresh Postgres volume
services/product-service        products and stock; owns the products database
services/order-service
  src/main/java/.../domain      order rules and status transitions
  src/main/java/.../service     use cases
  src/main/java/.../api         HTTP API
  src/main/java/.../persistence database access
```

Tests use an in-memory H2 database. The running service uses PostgreSQL. Flyway applies each service's `src/main/resources/db/migration` on startup, and Hibernate only checks that the database matches the Java model.
