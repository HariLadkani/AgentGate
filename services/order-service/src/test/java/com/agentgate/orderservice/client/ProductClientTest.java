package com.agentgate.orderservice.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.agentgate.orderservice.api.dto.OrderLineRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ProductClientTest {

    private static final String RESERVATIONS = "http://products.test/api/v1/reservations";

    private MockRestServiceServer server;
    private ProductClient client;
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://products.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ProductClient(builder.build());
    }

    @Test
    void reserveSendsTheOrderAndReturnsPrices() {
        server.expect(requestTo(RESERVATIONS))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.orderId").value(orderId.toString()))
                .andExpect(jsonPath("$.lines[0].sku").value("SKU-1"))
                .andRespond(withSuccess(reservationJson(), MediaType.APPLICATION_JSON));

        Map<String, BigDecimal> prices = client.reserve(orderId, "USD", List.of(new OrderLineRequest(" SKU-1 ", 2)));

        assertEquals(0, new BigDecimal("19.99").compareTo(prices.get("SKU-1")));
        server.verify();
    }

    @Test
    void retriesOnceAfterAServerError() {
        server.expect(requestTo(RESERVATIONS)).andRespond(withServerError());
        server.expect(requestTo(RESERVATIONS))
                .andRespond(withSuccess(reservationJson(), MediaType.APPLICATION_JSON));

        client.reserve(orderId, "USD", List.of(new OrderLineRequest("SKU-1", 2)));

        server.verify();
    }

    @Test
    void reportsUnavailableAfterTwoServerErrors() {
        server.expect(ExpectedCount.times(2), requestTo(RESERVATIONS)).andRespond(withServerError());

        assertThrows(
                ProductServiceUnavailableException.class,
                () -> client.reserve(orderId, "USD", List.of(new OrderLineRequest("SKU-1", 2))));
        server.verify();
    }

    @Test
    void doesNotRetryARejection() {
        server.expect(ExpectedCount.once(), requestTo(RESERVATIONS))
                .andRespond(withStatus(HttpStatus.CONFLICT)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"status":409,"detail":"SKU-1: Only 1 in stock; cannot remove 2",
                                 "sku":"SKU-1","available":1,"requested":2}
                                """));

        StockReservationRejectedException ex = assertThrows(
                StockReservationRejectedException.class,
                () -> client.reserve(orderId, "USD", List.of(new OrderLineRequest("SKU-1", 2))));

        assertEquals(409, ex.getProductServiceStatus());
        assertEquals("SKU-1", ex.getSku());
        assertEquals(1, ex.getAvailable());
        assertEquals(2, ex.getRequested());
        server.verify();
    }

    @Test
    void releaseDeletesTheReservation() {
        server.expect(requestTo(RESERVATIONS + "/" + orderId))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withNoContent());

        client.release(orderId);

        server.verify();
    }

    private String reservationJson() {
        return """
                {"orderId":"%s","status":"RESERVED",
                 "lines":[{"sku":"SKU-1","quantity":2,"unitPrice":19.99}],
                 "createdAt":"2026-11-29T00:00:00Z","releasedAt":null}
                """.formatted(orderId);
    }
}
