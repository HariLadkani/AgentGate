package com.agentgate.productservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductEntityTest {

    @Test
    void normalizesInput() {
        ProductEntity product = new ProductEntity(
                UUID.randomUUID(), "  SKU-1  ", "  Black tee  ", "   ", new BigDecimal("19.9"), "usd", "  ");

        assertEquals("SKU-1", product.getSku());
        assertEquals("Black tee", product.getName());
        assertNull(product.getDescription());
        assertEquals(new BigDecimal("19.90"), product.getPrice());
        assertEquals("USD", product.getCurrency());
        assertNull(product.getImageUrl());
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    @Test
    void rejectsInvalidPrices() {
        assertThrows(IllegalArgumentException.class, () -> newProduct(new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class, () -> newProduct(new BigDecimal("1.999")));
        assertThrows(IllegalArgumentException.class, () -> newProduct(new BigDecimal("1000000000000.00")));
    }

    @Test
    void rejectsSkuThatCannotBeUsedInAUrl() {
        assertThrows(IllegalArgumentException.class, () -> new ProductEntity(
                UUID.randomUUID(), "SKU 1/2", "Tee", null, BigDecimal.ONE, "USD", null));
    }

    @Test
    void acceptsOnlyHttpImageUrls() {
        ProductEntity product = newProduct(BigDecimal.TEN);

        product.changeImageUrl(" https://cdn.example.com/tee.jpg ");
        assertEquals("https://cdn.example.com/tee.jpg", product.getImageUrl());

        assertThrows(IllegalArgumentException.class, () -> product.changeImageUrl("ftp://example.com/tee.jpg"));
        assertThrows(IllegalArgumentException.class, () -> product.changeImageUrl("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> product.changeImageUrl("/images/tee.jpg"));
        assertThrows(IllegalArgumentException.class, () -> product.changeImageUrl("https://exa mple.com/x.jpg"));
        assertEquals("https://cdn.example.com/tee.jpg", product.getImageUrl());

        product.changeImageUrl(null);
        assertNull(product.getImageUrl());
    }

    @Test
    void changesPrice() {
        ProductEntity product = newProduct(new BigDecimal("10.00"));

        product.changePrice(new BigDecimal("12.5"));

        assertEquals(new BigDecimal("12.50"), product.getPrice());
    }

    @Test
    void statusChangesAreRepeatable() {
        ProductEntity product = newProduct(BigDecimal.TEN);

        product.deactivate();
        product.deactivate();
        assertEquals(ProductStatus.INACTIVE, product.getStatus());

        product.activate();
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    private static ProductEntity newProduct(BigDecimal price) {
        return new ProductEntity(UUID.randomUUID(), "SKU-1", "Tee", null, price, "USD", null);
    }
}
