package com.deepsheth.razorpay.payment_service.client;

import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import com.deepsheth.razorpay.common_lib.dto.VaultChargeRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "vault-service", path = "/internal/vault")
public interface VaultServiceClient {

    @PostMapping("/charge")
    PaymentProcessorResponse charge(@RequestBody VaultChargeRequest vaultChargeRequest);
}
