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

Create a product with stock, then order it:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8082/api/v1/products `
  -ContentType "application/json" `
  -Body '{"sku":"SKU-TEE-BLK-M","name":"Black tee","price":19.99,"currency":"USD","initialQuantity":10}'

Invoke-RestMethod -Method Post -Uri http://localhost:8081/api/v1/orders `
  -Headers @{ "Idempotency-Key" = "demo-1"; "X-Agent-Id" = "agent-checkout" } `
  -ContentType "application/json" `
  -Body '{"customerId":"cust-1001","currency":"USD","lines":[{"sku":"SKU-TEE-BLK-M","quantity":2}]}'
```

Sending the same `Idempotency-Key` again returns the original order and does not take stock again. That is how an agent retry stays safe.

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
| `POST /api/v1/orders/{id}/cancel` | Cancel from `CREATED` or `PAID` and put the stock back. Body `{"reason":"..."}` is optional. Repeating it on a cancelled order only repeats the stock release. |

### Orders and stock

Humans and agents create orders through the same `POST /api/v1/orders`. Order lines carry only `sku` and `quantity`. The price comes from the product service.

1. The order service generates the order id and calls `POST /api/v1/reservations` on the product service with every line.
2. The product service checks that each SKU exists, is `ACTIVE`, and is priced in the order's currency. It then takes the stock for all lines in one transaction and returns the current prices. If any line fails, nothing is taken.
3. The order service saves the order with those prices. If the save fails, it releases the reservation.
4. Cancelling an order calls `DELETE /api/v1/reservations/{orderId}`, which puts the stock back.

Both product service calls are keyed by order id, so the order service retries each once after a timeout or server error without taking or returning stock twice.

| Outcome | Status |
| --- | --- |
| Not enough stock, or product inactive | 409, with `sku`, and `available` and `requested` for stock |
| Unknown SKU, or wrong currency | 400 |
| Product service unreachable after one retry | 503. Retry with the same `Idempotency-Key`. |

Known gap: if the order service stops after the stock is reserved but before the order is saved, that stock stays reserved with no order. Nothing cleans it up yet.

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
| `POST /api/v1/products/{sku}/inventory/adjustments` | Body `{"delta": 5}` adds stock, `{"delta": -2}` removes it. Returns 409 if stock would go below zero. Use it to restock or correct stock. |
| `POST /api/v1/reservations` | Take stock for an order. Body `{"orderId": "...", "currency": "USD", "lines": [{"sku": "...", "quantity": 2}]}`. All lines or none. Repeating the same request returns the same reservation. |
| `DELETE /api/v1/reservations/{orderId}` | Put an order's stock back. Repeating it does nothing. |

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
