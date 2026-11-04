package com.deepsheth.razorpay.merchant_service.dto.request;

import com.deepsheth.razorpay.common_lib.enums.Environment;

public record CreateApiKeyRequest(
        Environment environment
) {
}
