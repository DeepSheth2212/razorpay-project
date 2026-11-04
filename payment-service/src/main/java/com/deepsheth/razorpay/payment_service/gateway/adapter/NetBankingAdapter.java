package com.deepsheth.razorpay.payment_service.gateway.adapter;

import com.deepsheth.razorpay.common_lib.enums.PaymentMethod;
import com.deepsheth.razorpay.payment_service.gateway.PaymentAdapter;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentRequest;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentResult;
import com.deepsheth.razorpay.payment_service.processor.PaymentProcessorRouter;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorRequest;
import com.deepsheth.razorpay.common_lib.dto.PaymentProcessorResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class NetBankingAdapter implements PaymentAdapter {

    private final PaymentProcessorRouter paymentProcessorRouter;

    @Override
    public PaymentResult initiate(PaymentRequest request) {
        log.info("Initiating Payment with Net Banking adapter, paymentId: {}", request.paymentId());
        try {
            PaymentProcessorRequest paymentProcessorRequest = PaymentProcessorRequest.nonCard(request.paymentId(), PaymentMethod.NETBANKING, request.amount(), request.methodDetails());
            PaymentProcessorResponse paymentProcessorResponse = paymentProcessorRouter.charge(paymentProcessorRequest);
            return switch (paymentProcessorResponse) {
                case PaymentProcessorResponse.Failure failure ->
                        new PaymentResult.Failure(failure.errorCode(), failure.errorDescription());
                case PaymentProcessorResponse.Pending pending -> new PaymentResult.Pending(pending.processorRef());
                case PaymentProcessorResponse.Success success -> new PaymentResult.Success(success.processorRef());
            };
        } catch (Exception e) {
            log.warn("NetBanking failed, paymentId: {}",request.paymentId(), e);
            return new PaymentResult.Failure("NBK_FAILED", e.getMessage());
        }
    }

    @Override
    public PaymentResult capture(UUID paymentId) {
        return new PaymentResult.Success("NBK_REF");
    }
}
