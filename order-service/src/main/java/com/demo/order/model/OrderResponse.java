package com.demo.order.model;

import java.math.BigDecimal;

public record OrderResponse(
        String orderId,
        String sku,
        int quantity,
        BigDecimal totalAmount,
        String status
) {
}
