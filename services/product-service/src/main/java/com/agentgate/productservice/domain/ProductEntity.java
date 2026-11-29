package com.agentgate.productservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

@Entity
@Table(name = "products", uniqueConstraints = @UniqueConstraint(name = "uk_products_sku", columnNames = "sku"))
public class ProductEntity {

    public static final int SKU_MAX_LENGTH = 64;
    public static final int NAME_MAX_LENGTH = 255;
    public static final int DESCRIPTION_MAX_LENGTH = 2000;
    public static final int IMAGE_URL_MAX_LENGTH = 2048;

    private static final Pattern SKU_PATTERN = Pattern.compile("[A-Za-z0-9._-]+");
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("[A-Za-z]{3}");
    private static final int PRICE_PRECISION = 14;
    private static final int PRICE_SCALE = 2;

    @Id
    private UUID id;

    @Column(nullable = false, length = SKU_MAX_LENGTH)
    private String sku;

    @Column(nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    @Column(nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal price;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "image_url", length = IMAGE_URL_MAX_LENGTH)
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProductEntity() {
    }

    public ProductEntity(
            UUID id,
            String sku,
            String name,
            String description,
            BigDecimal price,
            String currency,
            String imageUrl) {
        this.id = id;
        this.sku = normalizeSku(sku);
        this.name = requireText(name, "Name", NAME_MAX_LENGTH);
        this.description = normalizeDescription(description);
        this.price = normalizePrice(price);
        this.currency = normalizeCurrency(currency);
        this.imageUrl = normalizeImageUrl(imageUrl);
        this.status = ProductStatus.ACTIVE;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void changePrice(BigDecimal newPrice) {
        BigDecimal normalized = normalizePrice(newPrice);
        if (normalized.compareTo(price) != 0) {
            this.price = normalized;
            touch();
        }
    }

    /** Passing null or blank removes the image. */
    public void changeImageUrl(String newImageUrl) {
        String normalized = normalizeImageUrl(newImageUrl);
        if (!Objects.equals(normalized, imageUrl)) {
            this.imageUrl = normalized;
            touch();
        }
    }

    public void activate() {
        changeStatus(ProductStatus.ACTIVE);
    }

    public void deactivate() {
        changeStatus(ProductStatus.INACTIVE);
    }

    private void changeStatus(ProductStatus next) {
        if (status != next) {
            this.status = next;
            touch();
        }
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    private static String normalizeSku(String sku) {
        String value = requireText(sku, "SKU", SKU_MAX_LENGTH);
        if (!SKU_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("SKU may contain only letters, digits, '.', '_' and '-'");
        }
        return value;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be " + maxLength + " characters or fewer");
        }
        return trimmed;
    }

    private static String normalizeDescription(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > DESCRIPTION_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "Description must be " + DESCRIPTION_MAX_LENGTH + " characters or fewer");
        }
        return trimmed;
    }

    private static BigDecimal normalizePrice(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Price must be zero or greater");
        }
        BigDecimal scaled;
        try {
            scaled = value.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Price can have at most " + PRICE_SCALE + " decimal places");
        }
        if (scaled.precision() > PRICE_PRECISION) {
            throw new IllegalArgumentException("Price is too large");
        }
        return scaled;
    }

    private static String normalizeImageUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > IMAGE_URL_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "Image URL must be " + IMAGE_URL_MAX_LENGTH + " characters or fewer");
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Image URL is not a valid URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
            throw new IllegalArgumentException("Image URL must be an absolute http or https URL");
        }
        return trimmed;
    }

    private static String normalizeCurrency(String value) {
        if (value == null || !CURRENCY_PATTERN.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code");
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public UUID getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public ProductStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
