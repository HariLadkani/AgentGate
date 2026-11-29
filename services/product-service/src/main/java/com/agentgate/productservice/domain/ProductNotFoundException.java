package com.agentgate.productservice.domain;

public class ProductNotFoundException extends RuntimeException {

    private final String sku;

    public ProductNotFoundException(String sku) {
        super("Product " + sku + " was not found");
        this.sku = sku;
    }

    public String getSku() {
        return sku;
    }
}
