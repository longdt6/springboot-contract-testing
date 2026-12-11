package com.demo.inventory.exception;

import com.demo.inventory.model.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Centralized REST exception mapping.
 * Verified directly by @WebMvcTest Pact Provider tests (e.g., 404 PRODUCT_NOT_FOUND contract).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InventoryNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleInventoryNotFound(InventoryNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("PRODUCT_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(ExternalPricingException.class)
    public ResponseEntity<ErrorResponse> handleExternalPricingFailure(ExternalPricingException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse("PRICING_SERVICE_UNAVAILABLE", ex.getMessage()));
    }
}
