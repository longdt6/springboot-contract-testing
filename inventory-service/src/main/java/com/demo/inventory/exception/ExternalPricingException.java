package com.demo.inventory.exception;

public class ExternalPricingException extends RuntimeException {

    public ExternalPricingException(String message, Throwable cause) {
        super(message, cause);
    }
}
