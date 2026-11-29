package com.agentgate.productservice.service;

import com.agentgate.productservice.api.dto.CreateProductRequest;
import com.agentgate.productservice.api.dto.ProductResponse;
import com.agentgate.productservice.domain.DuplicateSkuException;
import com.agentgate.productservice.domain.InventoryEntity;
import com.agentgate.productservice.domain.ProductEntity;
import com.agentgate.productservice.domain.ProductNotFoundException;
import com.agentgate.productservice.domain.ProductStatus;
import com.agentgate.productservice.persistence.InventoryRepository;
import com.agentgate.productservice.persistence.ProductRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository products;
    private final InventoryRepository inventory;

    public ProductService(ProductRepository products, InventoryRepository inventory) {
        this.products = products;
        this.inventory = inventory;
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        ProductEntity product = new ProductEntity(
                UUID.randomUUID(),
                request.sku(),
                request.name(),
                request.description(),
                request.price(),
                request.currency(),
                request.imageUrl());
        if (products.existsBySku(product.getSku())) {
            throw new DuplicateSkuException(product.getSku());
        }
        int initialQuantity = request.initialQuantity() == null ? 0 : request.initialQuantity();
        InventoryEntity stock = new InventoryEntity(product.getId(), initialQuantity);

        products.saveAndFlush(product);
        inventory.saveAndFlush(stock);
        log.info("Created product {} with {} in stock", product.getSku(), initialQuantity);
        return toResponse(product, stock);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(String sku) {
        ProductEntity product = find(sku);
        return toResponse(product, stockOf(product));
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> list(ProductStatus status, Pageable pageable) {
        Page<ProductEntity> page = status == null
                ? products.findAll(pageable)
                : products.findByStatus(status, pageable);
        Map<UUID, InventoryEntity> stockById = inventory
                .findAllById(page.map(ProductEntity::getId).getContent())
                .stream()
                .collect(Collectors.toMap(InventoryEntity::getProductId, Function.identity()));
        return page.map(product -> {
            InventoryEntity stock = stockById.get(product.getId());
            if (stock == null) {
                throw missingInventory(product);
            }
            return toResponse(product, stock);
        });
    }

    @Transactional
    public ProductResponse changePrice(String sku, BigDecimal price) {
        ProductEntity product = find(sku);
        product.changePrice(price);
        products.saveAndFlush(product);
        log.info("Changed price of {} to {} {}", product.getSku(), product.getPrice(), product.getCurrency());
        return toResponse(product, stockOf(product));
    }

    @Transactional
    public ProductResponse changeImageUrl(String sku, String imageUrl) {
        ProductEntity product = find(sku);
        product.changeImageUrl(imageUrl);
        products.saveAndFlush(product);
        return toResponse(product, stockOf(product));
    }

    @Transactional
    public ProductResponse activate(String sku) {
        ProductEntity product = find(sku);
        product.activate();
        products.saveAndFlush(product);
        return toResponse(product, stockOf(product));
    }

    @Transactional
    public ProductResponse deactivate(String sku) {
        ProductEntity product = find(sku);
        product.deactivate();
        products.saveAndFlush(product);
        return toResponse(product, stockOf(product));
    }

    @Transactional
    public ProductResponse adjustInventory(String sku, int delta) {
        ProductEntity product = find(sku);
        InventoryEntity stock = inventory.findForUpdate(product.getId())
                .orElseThrow(() -> missingInventory(product));
        stock.adjust(delta);
        inventory.saveAndFlush(stock);
        log.info("Adjusted stock of {} by {} to {}", product.getSku(), delta, stock.getQuantityOnHand());
        return toResponse(product, stock);
    }

    private ProductEntity find(String sku) {
        return products.findBySku(sku.trim()).orElseThrow(() -> new ProductNotFoundException(sku));
    }

    private InventoryEntity stockOf(ProductEntity product) {
        return inventory.findById(product.getId()).orElseThrow(() -> missingInventory(product));
    }

    private static IllegalStateException missingInventory(ProductEntity product) {
        return new IllegalStateException("Product " + product.getSku() + " has no inventory row");
    }

    private static ProductResponse toResponse(ProductEntity product, InventoryEntity stock) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCurrency(),
                product.getImageUrl(),
                product.getStatus(),
                stock.getQuantityOnHand(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }
}
