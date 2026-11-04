package com.deepsheth.razorpay.merchant_service.service;

import com.deepsheth.razorpay.merchant_service.dto.request.CreateApiKeyRequest;
import com.deepsheth.razorpay.merchant_service.dto.response.ApiKeyResponse;
import com.deepsheth.razorpay.merchant_service.dto.response.CreateApiKeyResponse;

import java.util.List;
import java.util.UUID;

public interface ApiKeyService {
    CreateApiKeyResponse createApiKey(UUID merchantId, CreateApiKeyRequest request);

    List<ApiKeyResponse> listByMechant(UUID merchantId);

    void revokeApiKey(UUID merchantId, UUID keyId);

    CreateApiKeyResponse rotate(UUID merchantId, UUID keyId);
}
