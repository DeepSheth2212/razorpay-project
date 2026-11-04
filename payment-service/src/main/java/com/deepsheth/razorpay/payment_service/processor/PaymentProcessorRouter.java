package com.deepsheth.razorpay.payment_service.processor;

import com.deepsheth.razorpay.common_lib.enums.PaymentMethod;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorRequest;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentProcessorRouter {
    private final Map<PaymentMethod, PaymentProcessor> paymentProcessors;

    public PaymentProcessorResponse charge(PaymentProcessorRequest request) {
        PaymentProcessor processor = paymentProcessors.get(request.method());
        if(processor == null) {
            throw new IllegalArgumentException();
        }
        return processor.charge(request);
    }
}
