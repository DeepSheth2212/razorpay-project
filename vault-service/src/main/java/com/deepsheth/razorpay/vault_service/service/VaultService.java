package com.deepsheth.razorpay.vault_service.service;

import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import com.deepsheth.razorpay.common_lib.entity.Money;
import com.deepsheth.razorpay.vault_service.dto.request.TokenizeRequest;
import com.deepsheth.razorpay.vault_service.dto.response.TokenizeResponse;

import java.util.Map;
import java.util.UUID;

public interface VaultService {
    TokenizeResponse tokenize(TokenizeRequest tokenizeRequest, UUID merchantId);

    PaymentProcessorResponse charge(UUID paymentId, String token, Money amount, Map<String, Object> stringObjectMap);
}
