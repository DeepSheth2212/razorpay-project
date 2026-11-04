package com.deepsheth.razorpay.merchant_service.dto.response;

import com.deepsheth.razorpay.common_lib.enums.Environment;

import java.util.UUID;

public record CreateApiKeyResponse(
        UUID id,
        String keyId,
        String keySecret,
        Environment environment
) {
}
