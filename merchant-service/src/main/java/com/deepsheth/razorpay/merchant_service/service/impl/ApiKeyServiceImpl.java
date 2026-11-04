package com.deepsheth.razorpay.merchant_service.service.impl;

import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.common_lib.util.RandomizerUtil;
import com.deepsheth.razorpay.merchant_service.cache.ApiKeyCache;
import com.deepsheth.razorpay.merchant_service.cache.ApiKeyCacheEntry;
import com.deepsheth.razorpay.merchant_service.dto.request.CreateApiKeyRequest;
import com.deepsheth.razorpay.merchant_service.dto.response.ApiKeyResponse;
import com.deepsheth.razorpay.merchant_service.dto.response.CreateApiKeyResponse;
import com.deepsheth.razorpay.merchant_service.entity.ApiKey;
import com.deepsheth.razorpay.merchant_service.entity.Merchant;
import com.deepsheth.razorpay.merchant_service.mapper.ApiKeyMapper;
import com.deepsheth.razorpay.merchant_service.repository.ApiKeyRepository;
import com.deepsheth.razorpay.merchant_service.repository.MerchantRepository;
import com.deepsheth.razorpay.merchant_service.service.ApiKeyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
@Slf4j
@Transactional(readOnly = true) //it will bypass dirty checking
public class ApiKeyServiceImpl implements ApiKeyService {
    private final ApiKeyRepository apiKeyRepository;
    private final MerchantRepository merchantRepository;
    private final ApiKeyMapper apiKeyMapper;
    private final PasswordEncoder passwordEncoder;
    private final ApiKeyCache apiKeyCache;

    @Override
    @Transactional
    public CreateApiKeyResponse createApiKey(UUID merchantId, CreateApiKeyRequest request) {
        Merchant merchant = merchantRepository.findById(merchantId).orElseThrow(() -> new ResourceNotFoundException("Merchant", merchantId));
        String keyId = "rzp_" + request.environment().name().toLowerCase() + "_" + RandomizerUtil.randomBase64(24);
        String rawSecret = RandomizerUtil.randomBase64(40);
        ApiKey apiKey = ApiKey.builder()
                .merchant(merchant)
                .keyId(keyId)
                .keySecretHash(passwordEncoder.encode(rawSecret))
                .environment(request.environment())
                .build();

        apiKey = apiKeyRepository.save(apiKey);
        return new CreateApiKeyResponse(apiKey.getId(), keyId, rawSecret, apiKey.getEnvironment());
    }

    @Override
    public List<ApiKeyResponse> listByMechant(UUID merchantId) {
        return apiKeyMapper.toResponseList(apiKeyRepository.findByMerchant_Id(merchantId));
    }

    @Override
    @Transactional
    public void revokeApiKey(UUID merchantId, UUID keyId) {
        ApiKey apiKey = apiKeyRepository.findById(keyId)
                .filter(k -> k.getMerchant().getId().equals(merchantId))
                .orElseThrow(() -> new ResourceNotFoundException("ApiKey", keyId));
        apiKey.setEnabled(false);
        apiKeyCache.evict(apiKey.getKeyId());
//        apiKeyRepository.save(apiKey); beacuse we have added @Transactional
    }

    @Override
    @Transactional
    public CreateApiKeyResponse rotate(UUID merchantId, UUID keyId) {
        ApiKey apiKey = apiKeyRepository.findById(keyId)
                .filter(k -> k.getMerchant().getId().equals(merchantId))
                .orElseThrow(() -> new ResourceNotFoundException("ApiKey", keyId));
        if (!apiKey.isEnabled()) throw new RuntimeException("Cannot rotate a disabled key");
        String rawSecret = RandomizerUtil.randomBase64(40);
        apiKey.setPreviousKeySecretHash(apiKey.getKeySecretHash());
        apiKey.setKeySecretHash(passwordEncoder.encode(rawSecret));
        apiKey.setRotatedAt(LocalDateTime.now());
        apiKey.setGracePeriodExpiredAt(LocalDateTime.now().plusDays(1)); // 1 days grace period
        apiKey = apiKeyRepository.save(apiKey);
        apiKeyCache.evict(apiKey.getKeyId());
        apiKeyCache.put(apiKey.getKeyId(), new ApiKeyCacheEntry(apiKey.getKeyId(), apiKey.getKeySecretHash(), apiKey.getPreviousKeySecretHash(), apiKey.getGracePeriodExpiredAt(), apiKey.getMerchant().getId(), apiKey.getEnvironment(), apiKey.isEnabled()));
        return new CreateApiKeyResponse(apiKey.getId(), apiKey.getKeyId(), rawSecret, apiKey.getEnvironment());
    }
}
