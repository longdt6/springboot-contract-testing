package com.demo.inventory.model;

public record ErrorResponse(
        String code,
        String message
) {
}
