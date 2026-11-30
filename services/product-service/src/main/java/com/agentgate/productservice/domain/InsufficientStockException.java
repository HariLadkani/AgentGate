package com.agentgate.productservice.domain;

public class InsufficientStockException extends RuntimeException {

    private final String sku;
    private final int available;
    private final int requested;

    public InsufficientStockException(int available, int requested) {
        this(null, available, requested);
    }

    public InsufficientStockException(String sku, int available, int requested) {
        super((sku == null ? "" : sku + ": ") + "Only " + available + " in stock; cannot remove " + requested);
        this.sku = sku;
        this.available = available;
        this.requested = requested;
    }

    public String getSku() {
        return sku;
    }

    public int getAvailable() {
        return available;
    }

    public int getRequested() {
        return requested;
    }
}
