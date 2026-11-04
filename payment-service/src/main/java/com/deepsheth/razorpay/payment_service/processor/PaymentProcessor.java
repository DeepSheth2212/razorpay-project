package com.deepsheth.razorpay.payment_service.processor;

import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorRequest;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;

public interface PaymentProcessor {
    PaymentProcessorResponse charge(PaymentProcessorRequest request);
}
