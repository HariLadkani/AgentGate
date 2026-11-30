package com.agentgate.orderservice.api;

import static org.hamcrest.Matchers.closeTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.agentgate.orderservice.client.ProductClient;
import com.agentgate.orderservice.client.ProductServiceUnavailableException;
import com.agentgate.orderservice.client.StockReservationRejectedException;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductClient productClient;

    @BeforeEach
    void productServiceReservesEverything() {
        when(productClient.reserve(any(), any(), anyList()))
                .thenReturn(Map.of("SKU-TEE-BLK-M", new BigDecimal("19.99")));
    }

    @Test
    void createsGetsAndCancelsAnOrder() throws Exception {
        String id = createOrder("cust-1001", "create-1");

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "create-1")
                        .content(orderJson("cust-1001")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        verify(productClient, times(1)).reserve(eq(UUID.fromString(id)), eq("USD"), anyList());

        mockMvc.perform(get("/api/v1/orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value("cust-1001"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.lines[0].unitPrice", closeTo(19.99, 0.001)))
                .andExpect(jsonPath("$.totalAmount", closeTo(39.98, 0.001)))
                .andExpect(jsonPath("$.createdByAgentId").value("agent-checkout"));

        mockMvc.perform(get("/api/v1/orders").param("customerId", "cust-1001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id));

        mockMvc.perform(post("/api/v1/orders/" + id + "/confirm-payment"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mockMvc.perform(post("/api/v1/orders/" + id + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"customer changed their mind\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("customer changed their mind"));
        verify(productClient).release(UUID.fromString(id));

        mockMvc.perform(post("/api/v1/orders/" + id + "/start-fulfillment"))
                .andExpect(status().isConflict());
    }

    @Test
    void ignoresAPriceSentByTheCaller() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":"cust-price","currency":"USD",
                                 "lines":[{"sku":"SKU-TEE-BLK-M","quantity":1,"unitPrice":0.01}]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount", closeTo(19.99, 0.001)))
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        verify(productClient).reserve(eq(UUID.fromString(id)), eq("USD"), anyList());
    }

    @Test
    void retryingACancelReleasesStockAgain() throws Exception {
        String id = createOrder("cust-retry", "cancel-retry-1");
        doThrow(new ProductServiceUnavailableException("product service down", null))
                .doNothing()
                .when(productClient).release(UUID.fromString(id));

        mockMvc.perform(post("/api/v1/orders/" + id + "/cancel"))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(get("/api/v1/orders/" + id))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/v1/orders/" + id + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        verify(productClient, times(2)).release(UUID.fromString(id));
    }

    @Test
    void returnsConflictAndSavesNothingWhenStockIsShort() throws Exception {
        when(productClient.reserve(any(), any(), anyList()))
                .thenThrow(new StockReservationRejectedException(
                        409, "SKU-TEE-BLK-M: Only 1 in stock; cannot remove 2", "SKU-TEE-BLK-M", 1, 2));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson("cust-short")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.sku").value("SKU-TEE-BLK-M"))
                .andExpect(jsonPath("$.available").value(1))
                .andExpect(jsonPath("$.requested").value(2));

        mockMvc.perform(get("/api/v1/orders").param("customerId", "cust-short"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void returnsBadRequestForAnUnknownSku() throws Exception {
        when(productClient.reserve(any(), any(), anyList()))
                .thenThrow(new StockReservationRejectedException(
                        404, "Product SKU-NOPE was not found", "SKU-NOPE", null, null));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson("cust-unknown")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.sku").value("SKU-NOPE"));
    }

    @Test
    void returnsServiceUnavailableWhenTheProductServiceIsDown() throws Exception {
        when(productClient.reserve(any(), any(), anyList()))
                .thenThrow(new ProductServiceUnavailableException("timed out", null));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson("cust-down")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void shipsAPaidOrder() throws Exception {
        String id = createOrder("cust-ship", "ship-1");

        mockMvc.perform(post("/api/v1/orders/" + id + "/confirm-payment"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/orders/" + id + "/start-fulfillment"))
                .andExpect(jsonPath("$.status").value("FULFILLING"));
        mockMvc.perform(post("/api/v1/orders/" + id + "/ship"))
                .andExpect(jsonPath("$.status").value("SHIPPED"));
        mockMvc.perform(post("/api/v1/orders/" + id + "/deliver"))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
        mockMvc.perform(post("/api/v1/orders/" + id + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"too late\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsAnOrderWithNoLines() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":"cust-1","currency":"USD","lines":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundForUnknownOrder() throws Exception {
        mockMvc.perform(get("/api/v1/orders/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    private String createOrder(String customerId, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", idempotencyKey)
                        .header("X-Agent-Id", "agent-checkout")
                        .content(orderJson(customerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private static String orderJson(String customerId) {
        return """
                {
                  "customerId": "%s",
                  "currency": "usd",
                  "lines": [
                    {"sku": "SKU-TEE-BLK-M", "quantity": 2}
                  ]
                }
                """.formatted(customerId);
    }
}
