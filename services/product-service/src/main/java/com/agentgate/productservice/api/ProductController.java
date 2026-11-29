package com.agentgate.productservice.api;

import com.agentgate.productservice.api.dto.AdjustInventoryRequest;
import com.agentgate.productservice.api.dto.ChangeImageRequest;
import com.agentgate.productservice.api.dto.ChangePriceRequest;
import com.agentgate.productservice.api.dto.CreateProductRequest;
import com.agentgate.productservice.api.dto.ProductResponse;
import com.agentgate.productservice.domain.ProductStatus;
import com.agentgate.productservice.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    @Operation(summary = "Create a product and its inventory record")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse product = productService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sku}")
                .buildAndExpand(product.sku())
                .toUri();
        return ResponseEntity.created(location).body(product);
    }

    @GetMapping("/{sku}")
    @Operation(summary = "Get a product with its stock level")
    public ProductResponse get(@PathVariable String sku) {
        return productService.get(sku);
    }

    @GetMapping
    @Operation(summary = "List products, optionally by status")
    public Page<ProductResponse> list(
            @RequestParam(required = false) ProductStatus status,
            @PageableDefault(size = 20, sort = "sku") Pageable pageable) {
        return productService.list(status, pageable);
    }

    @PutMapping("/{sku}/price")
    @Operation(summary = "Change the current price")
    public ProductResponse changePrice(@PathVariable String sku, @Valid @RequestBody ChangePriceRequest request) {
        return productService.changePrice(sku, request.price());
    }

    @PutMapping("/{sku}/image")
    @Operation(summary = "Set or remove the product photo link")
    public ProductResponse changeImage(@PathVariable String sku, @Valid @RequestBody ChangeImageRequest request) {
        return productService.changeImageUrl(sku, request.imageUrl());
    }

    @PostMapping("/{sku}/activate")
    @Operation(summary = "Make a product available for sale")
    public ProductResponse activate(@PathVariable String sku) {
        return productService.activate(sku);
    }

    @PostMapping("/{sku}/deactivate")
    @Operation(summary = "Stop selling a product without deleting it")
    public ProductResponse deactivate(@PathVariable String sku) {
        return productService.deactivate(sku);
    }

    @PostMapping("/{sku}/inventory/adjustments")
    @Operation(summary = "Add stock with a positive delta or remove it with a negative delta")
    public ProductResponse adjustInventory(
            @PathVariable String sku, @Valid @RequestBody AdjustInventoryRequest request) {
        return productService.adjustInventory(sku, request.delta());
    }
}
