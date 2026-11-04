package com.deepsheth.razorpay.common_lib.exception;

import lombok.Getter;

@Getter
public class ResourceNotFoundException extends RuntimeException {

    private final String resourceName;
    private final Object identifier;

    public ResourceNotFoundException(String resourceName, Object identifier) {
        super(String.format("Resource not found: %s with identifier %s", resourceName, identifier));
        this.resourceName = resourceName;
        this.identifier = identifier;
    }
}
