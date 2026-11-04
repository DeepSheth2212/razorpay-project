package com.deepsheth.razorpay.payment_service.dto.response;

import com.deepsheth.razorpay.common_lib.entity.Money;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public record OrderResponse(
    UUID id,
    UUID merchantId,
    UUID customerId,
    String receipt,
    Money amount,
    Integer attempts,
    Map<String, Object> notes,
    LocalDateTime expiresAt,
    LocalDateTime createdAt
) {
}
