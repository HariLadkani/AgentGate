package com.agentgate.productservice.api;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class ProductApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsAndFetchesAProduct() throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("SKU-TEE-BLK-M", "19.99", 5)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/products/SKU-TEE-BLK-M")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/tee.jpg"))
                .andExpect(jsonPath("$.quantityOnHand").value(5));

        mockMvc.perform(get("/api/v1/products/SKU-TEE-BLK-M"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Black tee"))
                .andExpect(jsonPath("$.price", closeTo(19.99, 0.001)))
                .andExpect(jsonPath("$.quantityOnHand").value(5));
    }

    @Test
    void rejectsADuplicateSku() throws Exception {
        createProduct("SKU-DUP", "5.00", 0);

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("SKU-DUP", "6.00", 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.sku").value("SKU-DUP"));
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("BAD SKU", "5.00", 0)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("SKU-PRICE", "5.999", 0)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("SKU-STOCK", "5.00", -1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundForAnUnknownSku() throws Exception {
        mockMvc.perform(get("/api/v1/products/SKU-MISSING"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.sku").value("SKU-MISSING"));
    }

    @Test
    void changesPriceAndStatus() throws Exception {
        createProduct("SKU-MUG", "8.00", 0);

        mockMvc.perform(put("/api/v1/products/SKU-MUG/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\": 9.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price", closeTo(9.5, 0.001)));

        mockMvc.perform(post("/api/v1/products/SKU-MUG/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/products").param("status", "INACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].sku", hasItem("SKU-MUG")));
        mockMvc.perform(get("/api/v1/products").param("status", "ACTIVE"))
                .andExpect(jsonPath("$.content[*].sku", not(hasItem("SKU-MUG"))));

        mockMvc.perform(post("/api/v1/products/SKU-MUG/activate"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void setsAndRemovesTheImageLink() throws Exception {
        createProduct("SKU-CAP", "12.00", 0);

        mockMvc.perform(put("/api/v1/products/SKU-CAP/image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\": \"https://cdn.example.com/cap.jpg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/cap.jpg"));

        mockMvc.perform(put("/api/v1/products/SKU-CAP/image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\": \"not a url\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/products/SKU-CAP/image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\": null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").doesNotExist());
    }

    @Test
    void adjustsInventoryAndRefusesToOversell() throws Exception {
        createProduct("SKU-SOCKS", "4.00", 0);

        adjust("SKU-SOCKS", 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityOnHand").value(3));

        adjust("SKU-SOCKS", -5)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.available").value(3))
                .andExpect(jsonPath("$.requested").value(5));

        adjust("SKU-SOCKS", -3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityOnHand").value(0));

        adjust("SKU-SOCKS", 0)
                .andExpect(status().isBadRequest());
    }

    private void createProduct(String sku, String price, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(sku, price, quantity)))
                .andExpect(status().isCreated());
    }

    private ResultActions adjust(String sku, int delta) throws Exception {
        return mockMvc.perform(post("/api/v1/products/" + sku + "/inventory/adjustments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\": " + delta + "}"));
    }

    private static String productJson(String sku, String price, int quantity) {
        return """
                {
                  "sku": "%s",
                  "name": "Black tee",
                  "description": "Cotton, medium",
                  "price": %s,
                  "currency": "usd",
                  "initialQuantity": %d,
                  "imageUrl": "https://cdn.example.com/tee.jpg"
                }
                """.formatted(sku, price, quantity);
    }
}
