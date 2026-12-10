package com.demo.order.model;

public record OrderRequest(
        String sku,
        int quantity,
        String customerEmail
) {
}
