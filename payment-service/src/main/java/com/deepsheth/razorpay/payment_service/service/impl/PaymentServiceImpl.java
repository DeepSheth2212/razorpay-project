package com.deepsheth.razorpay.payment_service.service.impl;

import com.deepsheth.razorpay.common_lib.enums.EventAggregateType;
import com.deepsheth.razorpay.common_lib.enums.OrderStatus;
import com.deepsheth.razorpay.common_lib.enums.PaymentEvent;
import com.deepsheth.razorpay.common_lib.enums.PaymentStatus;
import com.deepsheth.razorpay.common_lib.exception.BusinessRuleViolationException;
import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.payment_service.dto.request.PaymentInitRequest;
import com.deepsheth.razorpay.payment_service.dto.response.PaymentResponse;
import com.deepsheth.razorpay.payment_service.entity.OrderRecord;
import com.deepsheth.razorpay.payment_service.entity.Payment;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentRequest;
import com.deepsheth.razorpay.payment_service.gateway.dto.PaymentResult;
import com.deepsheth.razorpay.payment_service.gateway.router.PaymentGatewayRouter;
import com.deepsheth.razorpay.payment_service.mapper.PaymentMapper;
import com.deepsheth.razorpay.payment_service.outbox.OutboxEventPublisher;
import com.deepsheth.razorpay.payment_service.repository.OrderRepository;
import com.deepsheth.razorpay.payment_service.repository.PaymentRepository;
import com.deepsheth.razorpay.payment_service.service.PaymentService;
import com.deepsheth.razorpay.payment_service.statemachine.PaymentTransitionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final PaymentMapper paymentMapper;
    private final PaymentTransitionService paymentTransitionService;
    private final OutboxEventPublisher eventPublisher;

    @Override
    @Transactional
//    @Transactional(isolation = Isolation.REPEATABLE_READ)
//    this would be useful if we don't call any third party service/API from our function and do all data ops from this function only. Because the REPEATABLE_READ will accquire lock when it is trying to save something and in our case before saving we are also calling third party service which will be not rollbacked by this isolation level. So in this scenario we want Pessimistic Lock at the start of the method so that concurrent thread do not move further in the function when One thread is already executing.

    public PaymentResponse initiate(UUID merchantId, PaymentInitRequest request) {
//        OrderRecord order = orderRepository.findByIdAndMerchantId(request.orderId(), merchantId).orElseThrow(() -> new ResourceNotFoundException("ORDER", request.orderId()));

        //on below method PessimisticWrite lock is used. So only one thread at a time can call below method which eventually provides us syncrhonized behaviour we want. And stops other thread from moving ahead in this function and call third party APIs when one thread is already working on that.
        OrderRecord order = orderRepository.findByIdAndMerchantIdForUpdate(request.orderId(), merchantId).orElseThrow(() -> new ResourceNotFoundException("ORDER", request.orderId()));
        if (order.getOrderStatus() != OrderStatus.CREATED && order.getOrderStatus() != OrderStatus.ATTEMPTED) {
            throw new BusinessRuleViolationException("ORDER_NOT_PAYABLE", "Order cannot accept payment in status: " + order.getOrderStatus());
        }
        order.setOrderStatus(OrderStatus.ATTEMPTED);
        order.setAttempts(order.getAttempts() + 1);

        Payment payment = Payment.builder()
                .order(order)
                .merchantId(merchantId)
                .amount(order.getAmount())
                .status(PaymentStatus.CREATED)
                .method(request.method())
                .methodDetails(request.methodDetails())
                .idempotencyKey(UUID.randomUUID().toString())
                .build();

        payment = paymentRepository.save(payment);

        PaymentRequest paymentRequest = new PaymentRequest(payment.getId(), request.orderId(), merchantId, order.getAmount(), request.method(), request.methodDetails());

        paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_ATTEMPT);

        PaymentResult result = paymentGatewayRouter.inititate(paymentRequest);
        switch (result) {
            case PaymentResult.Pending pending -> payment.setProcessorReference(pending.registrationRef());
            case PaymentResult.Failure failure -> {
//                payment.setStatus(PaymentStatus.FAILED);
                paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_FAIL);
                payment.setErrorCode(failure.errorCode());
                payment.setErrorDescription(failure.errorDescription());
            }
            case PaymentResult.Success success -> {
                log.info("Invalid state");
                return null;
            }
        }

        payment = paymentRepository.save(payment);
        orderRepository.save(order);

        eventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_CREATED",
                Map.of("orderId", payment.getOrder().getId().toString(),
                        "paymentId", payment.getId().toString(),
                        "merchantId", merchantId.toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod().name()
                ));

        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional
    public PaymentResponse capture(UUID merchantId, UUID paymentId) {

//        Payment payment = paymentRepository.findByIdAndMerchantId(paymentId, merchantId)
//                .orElseThrow(() -> new ResourceNotFoundException("PAYMENT", paymentId));

        Payment payment = paymentRepository.findByIdAndMerchantIdForUpdate(paymentId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("PAYMENT", paymentId));

//        payment.setStatus(PaymentStatus.CAPTURING);
        paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_REQUEST);
        PaymentResult paymentResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);
        if (paymentResult instanceof PaymentResult.Success) {
//            payment.setStatus(PaymentStatus.CAPTURED);
            paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_SUCCESS);
            payment.setCapturedAt(LocalDateTime.now());
            log.info("Payment captured, paymentID: {}", paymentId);
        } else if (paymentResult instanceof PaymentResult.Failure failure) {
//            payment.setStatus(PaymentStatus.AUTHORIZED);
            paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_FAIL);
            payment.setErrorCode(failure.errorCode());
            payment.setErrorDescription(failure.errorDescription());
            log.info("Payment captured failed, paymentID: {}", paymentId);
        }

        payment = paymentRepository.save(payment);

        eventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_STATUS_CHANGED",
                Map.of("orderId", payment.getOrder().getId(),
                        "paymentId", payment.getId(),
                        "merchantId", merchantId.toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", payment.getAmount().getAmountUnits(),
                        "amountCurrency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod().name()
                ));

        return paymentMapper.toResponse(payment);
    }

    //this is not simulation, this is real method
    @Override
    @Transactional
    public void resolveAuthorization(UUID paymentId, boolean approve, String bankRef, String errorCode, String errorDescription) {
//        Payment payment = paymentRepository.findById(paymentId).orElseThrow(() -> new ResourceNotFoundException("PAYMENT", paymentId));
        //pessimistic locking
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow(() -> new ResourceNotFoundException("PAYMENT", paymentId));

        if (payment.getStatus() != PaymentStatus.AUTHORIZING) {
            log.warn("Payment not in AUTHORIZING state, paymentId: {}, status: {}", paymentId, payment.getStatus());
            return;
        }
        OrderRecord order = payment.getOrder();

        if (approve) {
            paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_SUCCESS);
            payment.setBankReference(bankRef);
            payment.setAuthorizedAt(LocalDateTime.now());

            //AUTO-CAPTURE
            //Although auto capture is based on the merchant, whether he has enabled it or not. but here we are considering that merchant has auto captured on. So we are capturing payment as soon as it gets authorized from the bank.

            paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_REQUEST);
            PaymentResult captureResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);

            if (captureResult instanceof PaymentResult.Success) {
                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_SUCCESS);
                payment.setCapturedAt(LocalDateTime.now());
                order.setOrderStatus(OrderStatus.PAID);
            } else if (captureResult instanceof PaymentResult.Failure failure) {
                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_FAIL);
                payment.setErrorCode(failure.errorCode());
                payment.setErrorDescription(failure.errorDescription());
            }

        } else {
            paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_FAIL);
            payment.setErrorCode(errorCode);
            payment.setErrorDescription(errorDescription);
        }

        paymentRepository.save(payment);
        orderRepository.save(order);

        eventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_STATUS_CHANGED",
                Map.of("orderId", payment.getOrder().getId().toString(),
                        "paymentId", payment.getId().toString(),
                        "merchantId", payment.getMerchantId().toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", payment.getAmount().getAmountUnits(),
                        "amountCurrency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod().name()
                ));
    }
}
