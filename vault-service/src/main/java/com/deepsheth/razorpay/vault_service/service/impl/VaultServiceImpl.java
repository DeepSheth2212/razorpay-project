package com.deepsheth.razorpay.vault_service.service.impl;

import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorRequest;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import com.deepsheth.razorpay.common_lib.entity.Money;
import com.deepsheth.razorpay.common_lib.enums.CardBrand;
import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.common_lib.util.RandomizerUtil;
import com.deepsheth.razorpay.vault_service.config.VaultEncryptionConfig;
import com.deepsheth.razorpay.vault_service.dto.request.TokenizeRequest;
import com.deepsheth.razorpay.vault_service.dto.response.TokenizeResponse;
import com.deepsheth.razorpay.vault_service.entity.CardToken;
import com.deepsheth.razorpay.vault_service.entity.VaultCard;
import com.deepsheth.razorpay.vault_service.processor.CardPaymentProcessor;
import com.deepsheth.razorpay.vault_service.repository.CardTokenRepository;
import com.deepsheth.razorpay.vault_service.repository.VaultCardRepository;
import com.deepsheth.razorpay.vault_service.service.VaultService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class VaultServiceImpl implements VaultService {

    private final CardTokenRepository cardTokenRepository;
    private final VaultCardRepository vaultCardRepository;
    private final BytesEncryptor dekEncryptor;
    private final CardPaymentProcessor cardPaymentProcessor;

    @Override
    @Transactional
    public TokenizeResponse tokenize(TokenizeRequest tokenizeRequest, UUID merchantId) {
        String lastFour = tokenizeRequest.pan().substring(tokenizeRequest.pan().length() - 4);
        String bin = tokenizeRequest.pan().substring(0, 6);
        CardBrand brand = detectBrand(tokenizeRequest.pan());

        byte[] dek = KeyGenerators.secureRandom(32).generateKey();
        byte[] encryptedPan = VaultEncryptionConfig.panEncryptor(dek).encrypt(tokenizeRequest.pan().getBytes(StandardCharsets.UTF_8));
        byte[] encryptedDek = dekEncryptor.encrypt(encryptedPan);

        VaultCard vaultCard = VaultCard.builder()
                .brand(brand)
                .expiryMonth(tokenizeRequest.expiryMonth().toString())
                .expiryYear(tokenizeRequest.expiryYear().toString())
                .bin(bin)
                .lastFour(lastFour)
                .encryptedDek(encryptedDek)
                .encryptedPan(encryptedPan)
                .cardHolderName(tokenizeRequest.cardHolderName())
                .build();
        vaultCard = vaultCardRepository.save(vaultCard);

        String token = "tok_" + RandomizerUtil.randomBase64(32);

        cardTokenRepository.save(CardToken.builder()
                .vaultCard(vaultCard)
                .token(token)
                .customer(tokenizeRequest.customerId())
                .merchant(merchantId)
                .build());
        return new TokenizeResponse(token, lastFour, brand, tokenizeRequest.expiryMonth(), tokenizeRequest.expiryYear());
    }

    @Override
    @Transactional
    public PaymentProcessorResponse charge(UUID paymentId, String token, Money amount, Map<String, Object> methodDetails) {
        CardToken cardToken = cardTokenRepository.findByTokenAndRevokedAtIsNull(token)
                .orElseThrow(() -> new ResourceNotFoundException("CardToken", token));
        VaultCard vaultCard = cardToken.getVaultCard();
        byte[] panBytes = null;
        try {
            byte[] dek = dekEncryptor.decrypt(vaultCard.getEncryptedDek());
            panBytes = VaultEncryptionConfig.panEncryptor(dek).decrypt(vaultCard.getEncryptedPan());

            String pan = new String(panBytes, StandardCharsets.UTF_8);
            String expiry = vaultCard.getExpiryMonth() + "/" + vaultCard.getExpiryYear();

            PaymentProcessorRequest paymentProcessorRequest = PaymentProcessorRequest.card(paymentId, pan, expiry, amount, methodDetails);
            PaymentProcessorResponse paymentProcessorResponse = cardPaymentProcessor.charge(paymentProcessorRequest);
            log.info("Vault charge registered, token = {}****", token.substring(0, 4));
            return paymentProcessorResponse;
        } catch (Exception e) {
            log.warn("Vault charge failed, token = {}****", token.substring(0, 4));
            return new PaymentProcessorResponse.Failure("VAULT_CHARGE_FAILED", e.getMessage());
        } finally {
            if (panBytes != null) Arrays.fill(panBytes, (byte) 0);
        }
    }

    private CardBrand detectBrand(String pan) {
        if (pan.startsWith("4")) return CardBrand.VISA;
        if (pan.startsWith("5") || pan.startsWith("2")) return CardBrand.MASTERCARD;
        if (pan.startsWith("37") || pan.startsWith("34")) return CardBrand.AMEX;
        return CardBrand.RUPAY;
    }
}
