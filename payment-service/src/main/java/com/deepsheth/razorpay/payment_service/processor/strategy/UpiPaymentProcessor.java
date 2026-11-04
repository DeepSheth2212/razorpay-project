package com.deepsheth.razorpay.payment_service.processor.strategy;

import com.deepsheth.razorpay.common_lib.util.RandomizerUtil;
import com.deepsheth.razorpay.payment_service.processor.PaymentProcessor;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorRequest;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import org.springframework.stereotype.Component;

@Component
public class UpiPaymentProcessor implements PaymentProcessor {
    @Override
    public PaymentProcessorResponse charge(PaymentProcessorRequest request) {
        final String VPA_CODE_FAIL = "fail@okaxis";
        String vpaCode = request.methodDetails() != null ? request.methodDetails().get("vpa").toString() : null;
        if (VPA_CODE_FAIL.equals(vpaCode)) {
            return new PaymentProcessorResponse.Failure("UPI_REJECTED", "UPI rejected the transaction registration");
        }
        String processorRef = "NBK_PROCESSOR_" + RandomizerUtil.randomBase64(16);
        String bankRef = "BANK_REF" + RandomizerUtil.randomBase64(16);
        return new PaymentProcessorResponse.Pending(processorRef);
    }
}
