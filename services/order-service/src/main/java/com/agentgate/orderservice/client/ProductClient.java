package com.agentgate.orderservice.client;

import com.agentgate.orderservice.api.dto.OrderLineRequest;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Calls the product service's stock reservation API. Both calls are keyed by order id,
 * so a call whose outcome is unknown, such as a timeout, is retried once with the same order id.
 */
@Component
public class ProductClient {

    private static final Logger log = LoggerFactory.getLogger(ProductClient.class);

    private final RestClient http;

    public ProductClient(RestClient productServiceRestClient) {
        this.http = productServiceRestClient;
    }

    /** Reserves stock for every line and returns the current unit price of each SKU. */
    public Map<String, BigDecimal> reserve(UUID orderId, String currency, List<OrderLineRequest> lines) {
        ReserveRequest body = new ReserveRequest(
                orderId,
                currency,
                lines.stream().map(line -> new ReserveLine(line.sku().trim(), line.quantity())).toList());
        Reservation reservation = withOneRetry("reserve stock for order " + orderId, () -> http.post()
                .uri("/api/v1/reservations")
                .body(body)
                .retrieve()
                .body(Reservation.class));

        Map<String, BigDecimal> prices = new HashMap<>();
        if (reservation != null && reservation.lines() != null) {
            for (ReservedLine line : reservation.lines()) {
                prices.put(line.sku(), line.unitPrice());
            }
        }
        for (ReserveLine line : body.lines()) {
            if (prices.get(line.sku()) == null) {
                throw new IllegalStateException("Product service returned no price for " + line.sku());
            }
        }
        return prices;
    }

    /** Puts the order's reserved stock back. Calling it again, or for an order with no reservation, is harmless. */
    public void release(UUID orderId) {
        withOneRetry("release stock for order " + orderId, () -> http.delete()
                .uri("/api/v1/reservations/{orderId}", orderId)
                .retrieve()
                .toBodilessEntity());
    }

    private <T> T withOneRetry(String action, Supplier<T> call) {
        for (int attempt = 1; ; attempt++) {
            try {
                return call.get();
            } catch (HttpClientErrorException ex) {
                throw rejection(ex);
            } catch (HttpServerErrorException | ResourceAccessException ex) {
                if (attempt == 2) {
                    throw new ProductServiceUnavailableException("Could not " + action + ": " + ex.getMessage(), ex);
                }
                log.warn("Retrying after failed attempt to {}: {}", action, ex.getMessage());
            }
        }
    }

    private static StockReservationRejectedException rejection(HttpClientErrorException ex) {
        ProductProblem problem = null;
        try {
            problem = ex.getResponseBodyAs(ProductProblem.class);
        } catch (RuntimeException ignored) {
            // Not a problem-details body. The status code is still enough to report the rejection.
        }
        if (problem == null) {
            return new StockReservationRejectedException(ex.getStatusCode().value(), ex.getMessage(), null, null, null);
        }
        String detail = problem.detail() == null ? ex.getMessage() : problem.detail();
        return new StockReservationRejectedException(
                ex.getStatusCode().value(), detail, problem.sku(), problem.available(), problem.requested());
    }

    record ReserveRequest(UUID orderId, String currency, List<ReserveLine> lines) {
    }

    record ReserveLine(String sku, int quantity) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Reservation(UUID orderId, String status, List<ReservedLine> lines) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReservedLine(String sku, int quantity, BigDecimal unitPrice) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ProductProblem(String detail, String sku, Integer available, Integer requested) {
    }
}
