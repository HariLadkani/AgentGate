package com.agentgate.orderservice.api;

import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsGetsAndCancelsAnOrder() throws Exception {
        String id = createOrder("cust-1001", "create-1");

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "create-1")
                        .content(orderJson("cust-1001")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        mockMvc.perform(get("/api/v1/orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value("cust-1001"))
                .andExpect(jsonPath("$.currency").value("USD"))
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

        mockMvc.perform(post("/api/v1/orders/" + id + "/start-fulfillment"))
                .andExpect(status().isConflict());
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
                    {"sku": "SKU-TEE-BLK-M", "quantity": 2, "unitPrice": 19.99}
                  ]
                }
                """.formatted(customerId);
    }
}
