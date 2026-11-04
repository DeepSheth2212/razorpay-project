package com.deepsheth.razorpay.payment_service.gateway.router;

import com.deepsheth.razorpay.common_lib.enums.PaymentMethod;
import com.deepsheth.razorpay.payment_service.gateway.PaymentAdapter;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentRequest;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PaymentGatewayRouter {
    private final Map<PaymentMethod, PaymentAdapter> paymentAdapters;

    public PaymentResult inititate(PaymentRequest request) {
        PaymentAdapter adapter = paymentAdapters.get(request.method());
        if (adapter == null) {
            throw new IllegalArgumentException("Invalid request method: " + request.method());
        }
        return adapter.initiate(request);
    }

    public PaymentResult capture(PaymentMethod method, UUID paymentId) {
        PaymentAdapter adapter = paymentAdapters.get(method);
        if (adapter == null) {
            throw new IllegalArgumentException("No Payment adapter registered for this payment method: " + method);
        }
        return adapter.capture(paymentId);
    }
}
