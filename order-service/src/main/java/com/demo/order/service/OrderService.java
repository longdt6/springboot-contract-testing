package com.demo.order.service;

import com.demo.order.client.InventoryClient;
import com.demo.order.event.OrderCreatedEvent;
import com.demo.order.event.OrderEventPublisher;
import com.demo.order.model.InventoryResponse;
import com.demo.order.model.OrderRequest;
import com.demo.order.model.OrderResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class OrderService {

    private final InventoryClient inventoryClient;
    private final OrderEventPublisher eventPublisher;

    public OrderService(InventoryClient inventoryClient, OrderEventPublisher eventPublisher) {
        this.inventoryClient = inventoryClient;
        this.eventPublisher = eventPublisher;
    }

    public OrderResponse createOrder(OrderRequest request) {
        InventoryResponse inventory = inventoryClient.getInventory(request.sku())
                .orElseThrow(() -> new IllegalArgumentException("Product not found: " + request.sku()));

        if (inventory.availableQuantity() < request.quantity()) {
            throw new IllegalStateException("Insufficient stock for SKU: " + request.sku());
        }

        String orderId = UUID.randomUUID().toString();
        BigDecimal totalAmount = inventory.unitPrice().multiply(BigDecimal.valueOf(request.quantity()));

        OrderCreatedEvent event = new OrderCreatedEvent(
                orderId,
                request.sku(),
                request.quantity(),
                totalAmount,
                request.customerEmail(),
                Instant.now()
        );
        eventPublisher.publishOrderCreated(event);

        return new OrderResponse(orderId, request.sku(), request.quantity(), totalAmount, "CREATED");
    }
}
