package com.agentgate.productservice.domain;

public class ProductUnavailableException extends RuntimeException {

    private final String sku;

    public ProductUnavailableException(String sku) {
        super("Product " + sku + " is not available for sale");
        this.sku = sku;
    }

    public String getSku() {
        return sku;
    }
}
