package com.deepsheth.razorpay.payment_service.statemachine;

import com.deepsheth.razorpay.common_lib.enums.PaymentActor;
import com.deepsheth.razorpay.common_lib.enums.PaymentEvent;
import com.deepsheth.razorpay.common_lib.enums.PaymentStatus;
import com.deepsheth.razorpay.payment_service.entity.Payment;
import com.deepsheth.razorpay.payment_service.entity.PaymentTransitionLog;
import com.deepsheth.razorpay.payment_service.repository.PaymentTransitionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PaymentTransitionService {
    private final PaymentTransitionLogRepository paymentTransitionLogRepository;
    private final PaymentStateMachine paymentStateMachine;

    public PaymentStatus apply(Payment payment, PaymentEvent paymentEvent) {
        PaymentStatus next = paymentStateMachine.transition(payment.getStatus(), paymentEvent);
        PaymentTransitionLog paymentTransitionLog = PaymentTransitionLog.builder()
                .payment(payment)
                .fromStatus(payment.getStatus())
                .event(paymentEvent)
                .toStatus(next)
                .actor(PaymentActor.SYSTEM) //TODO: fetch merchant context to find actor
                .occurredAt(LocalDateTime.now())
                .build();
        paymentTransitionLogRepository.save(paymentTransitionLog);
        payment.setStatus(next);
        return next;
    }
}
