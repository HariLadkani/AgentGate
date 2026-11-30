package com.agentgate.orderservice.client;

/** The product service refused the request, for example because a SKU is unknown or out of stock. */
public class StockReservationRejectedException extends RuntimeException {

    private final int productServiceStatus;
    private final String sku;
    private final Integer available;
    private final Integer requested;

    public StockReservationRejectedException(
            int productServiceStatus, String message, String sku, Integer available, Integer requested) {
        super(message);
        this.productServiceStatus = productServiceStatus;
        this.sku = sku;
        this.available = available;
        this.requested = requested;
    }

    public int getProductServiceStatus() {
        return productServiceStatus;
    }

    public String getSku() {
        return sku;
    }

    public Integer getAvailable() {
        return available;
    }

    public Integer getRequested() {
        return requested;
    }
}
