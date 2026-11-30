package com.agentgate.productservice.api;

import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReservationApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void reservesEveryLineAndReturnsCurrentPrices() throws Exception {
        createProduct("RSV-TEE", "19.99", "usd", 10);
        createProduct("RSV-MUG", "8.00", "usd", 4);
        UUID orderId = UUID.randomUUID();

        reserve(orderId, "USD", line("RSV-TEE", 2), line("RSV-MUG", 1), line("RSV-TEE", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESERVED"))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[?(@.sku == 'RSV-TEE')].quantity").value(3))
                .andExpect(jsonPath("$.lines[0].unitPrice", closeTo(8.00, 0.001)));

        expectStock("RSV-TEE", 7);
        expectStock("RSV-MUG", 3);
    }

    @Test
    void retryingTheSameReservationDoesNotTakeStockTwice() throws Exception {
        createProduct("RSV-CAP", "12.00", "usd", 5);
        UUID orderId = UUID.randomUUID();

        reserve(orderId, "USD", line("RSV-CAP", 2)).andExpect(status().isOk());
        reserve(orderId, "USD", line("RSV-CAP", 2)).andExpect(status().isOk());
        expectStock("RSV-CAP", 3);

        reserve(orderId, "USD", line("RSV-CAP", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.orderId").value(orderId.toString()));
        expectStock("RSV-CAP", 3);
    }

    @Test
    void takesNothingWhenOneLineIsShort() throws Exception {
        createProduct("RSV-SOCK", "4.00", "usd", 5);
        createProduct("RSV-SCARF", "15.00", "usd", 1);

        reserve(UUID.randomUUID(), "USD", line("RSV-SOCK", 2), line("RSV-SCARF", 3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.sku").value("RSV-SCARF"))
                .andExpect(jsonPath("$.available").value(1))
                .andExpect(jsonPath("$.requested").value(3));

        expectStock("RSV-SOCK", 5);
        expectStock("RSV-SCARF", 1);
    }

    @Test
    void rejectsUnknownInactiveAndWrongCurrencyProducts() throws Exception {
        createProduct("RSV-OLD", "3.00", "usd", 5);
        mockMvc.perform(post("/api/v1/products/RSV-OLD/deactivate")).andExpect(status().isOk());
        createProduct("RSV-EURO", "3.00", "eur", 5);

        reserve(UUID.randomUUID(), "USD", line("RSV-NOPE", 1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.sku").value("RSV-NOPE"));
        reserve(UUID.randomUUID(), "USD", line("RSV-OLD", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.sku").value("RSV-OLD"));
        reserve(UUID.randomUUID(), "USD", line("RSV-EURO", 1))
                .andExpect(status().isBadRequest());

        expectStock("RSV-OLD", 5);
        expectStock("RSV-EURO", 5);
    }

    @Test
    void releasePutsStockBackOnce() throws Exception {
        createProduct("RSV-BAG", "30.00", "usd", 6);
        UUID orderId = UUID.randomUUID();
        reserve(orderId, "USD", line("RSV-BAG", 4)).andExpect(status().isOk());
        expectStock("RSV-BAG", 2);

        release(orderId).andExpect(status().isNoContent());
        release(orderId).andExpect(status().isNoContent());
        expectStock("RSV-BAG", 6);

        reserve(orderId, "USD", line("RSV-BAG", 4)).andExpect(status().isConflict());
        expectStock("RSV-BAG", 6);
    }

    @Test
    void releaseBeforeReserveBlocksALateReservation() throws Exception {
        createProduct("RSV-HAT", "9.00", "usd", 3);
        UUID orderId = UUID.randomUUID();

        release(orderId).andExpect(status().isNoContent());
        reserve(orderId, "USD", line("RSV-HAT", 1)).andExpect(status().isConflict());
        expectStock("RSV-HAT", 3);
    }

    @Test
    void rejectsAnInvalidReservationRequest() throws Exception {
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + UUID.randomUUID() + "\",\"currency\":\"USD\",\"lines\":[]}"))
                .andExpect(status().isBadRequest());
        reserve(UUID.randomUUID(), "USD", line("RSV-ZERO", 0)).andExpect(status().isBadRequest());
    }

    private void createProduct(String sku, String price, String currency, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"%s","name":"Test product","price":%s,"currency":"%s","initialQuantity":%d}
                                """.formatted(sku, price, currency, quantity)))
                .andExpect(status().isCreated());
    }

    private ResultActions reserve(UUID orderId, String currency, String... lines) throws Exception {
        return mockMvc.perform(post("/api/v1/reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":\"%s\",\"currency\":\"%s\",\"lines\":[%s]}"
                        .formatted(orderId, currency, String.join(",", lines))));
    }

    private ResultActions release(UUID orderId) throws Exception {
        return mockMvc.perform(delete("/api/v1/reservations/" + orderId));
    }

    private void expectStock(String sku, int quantity) throws Exception {
        mockMvc.perform(get("/api/v1/products/" + sku))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityOnHand").value(quantity));
    }

    private static String line(String sku, int quantity) {
        return "{\"sku\":\"%s\",\"quantity\":%d}".formatted(sku, quantity);
    }
}
