package com.deepsheth.razorpay.payment_service.service.impl;

import com.deepsheth.razorpay.common_lib.dto.FindOrCreateCustomerRequest;
import com.deepsheth.razorpay.common_lib.enums.EventAggregateType;
import com.deepsheth.razorpay.common_lib.enums.OrderStatus;
import com.deepsheth.razorpay.common_lib.exception.BusinessRuleViolationException;
import com.deepsheth.razorpay.common_lib.exception.DuplicateResourceException;
import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.payment_service.client.CustomerServiceClient;
import com.deepsheth.razorpay.payment_service.dto.request.CreateOrderRequest;
import com.deepsheth.razorpay.payment_service.dto.response.OrderResponse;
import com.deepsheth.razorpay.payment_service.dto.response.PaymentResponse;
import com.deepsheth.razorpay.payment_service.entity.OrderRecord;
import com.deepsheth.razorpay.payment_service.entity.Payment;
import com.deepsheth.razorpay.payment_service.mapper.OrderMapper;
import com.deepsheth.razorpay.payment_service.mapper.PaymentMapper;
import com.deepsheth.razorpay.payment_service.outbox.OutboxEventPublisher;
import com.deepsheth.razorpay.payment_service.repository.OrderRepository;
import com.deepsheth.razorpay.payment_service.repository.PaymentRepository;
import com.deepsheth.razorpay.payment_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PaymentMapper paymentMapper;
    private final OrderMapper orderMapper;
    private final CustomerServiceClient customerServiceClient;
    private final OutboxEventPublisher outboxEventPublisher;

    @Value("${payment.order.default-order-expiry-minutes: 30}")
    private int defaultOrderExpiryMinutes;

    @Override
    @Transactional
    public OrderResponse create(UUID merchantId, CreateOrderRequest request) {

        if (request.receipt() != null && orderRepository.existsByMerchantIdAndReceipt(merchantId, request.receipt())) {
            throw new DuplicateResourceException("ORDER_RECEIPT_DUPLICATE", "Order with receipt already exists: " + request.receipt());
        }

        UUID customerId = null;

        if (request.customer() != null) {
            customerId = customerServiceClient.findOrCreate(new FindOrCreateCustomerRequest(merchantId, request.customer().email(), request.customer().name(), request.customer().phone()));
        }

        OrderRecord order = OrderRecord.builder()
                .receipt(request.receipt())
                .amount(request.amount())
                .notes(request.notes())
                .merchantId(merchantId)
                .customerId(customerId)
                .orderStatus(OrderStatus.CREATED)
                .expiresAt(request.expiresAt() != null ? request.expiresAt() : LocalDateTime.now().plusMinutes(defaultOrderExpiryMinutes))
                .build();

        order = orderRepository.save(order);

        outboxEventPublisher.publish(EventAggregateType.ORDER, order.getId(), "ORDER_CREATED",
                Map.of("orderId", order.getId().toString(),
                        "merchantId", order.getMerchantId().toString(),
                        "orderStatus", order.getOrderStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency()
                ));

        return new OrderResponse(order.getId(), order.getMerchantId(), order.getCustomerId(), order.getReceipt(), order.getAmount(), order.getAttempts(), order.getNotes(), order.getExpiresAt(), null);
    }

    @Override
    public OrderResponse getById(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER", orderId));
//        return new OrderResponse(order.getId(), order.getMerchantId(), order.getReceipt(), order.getAmount(), order.getAttempts(), order.getNotes(), order.getExpiresAt(), null);
        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional
    public OrderResponse cancel(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER", orderId));
        OrderStatus orderStatus = order.getOrderStatus();
        if (orderStatus == OrderStatus.CANCELLED || orderStatus == OrderStatus.PAID) {
            throw new BusinessRuleViolationException("ORDER_CANNOT_CANCEL", "Cannot cancel order with status: " + orderStatus.name());
        }
        order.setOrderStatus(OrderStatus.CANCELLED);
        order = orderRepository.save(order);

        outboxEventPublisher.publish(EventAggregateType.ORDER, order.getId(), "ORDER_CANCELLED",
                Map.of("orderId", order.getId().toString(),
                        "merchantId", order.getMerchantId().toString(),
                        "orderStatus", order.getOrderStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency()
                ));

        return orderMapper.toResponse(order);
    }

    @Override
    public List<PaymentResponse> listPayments(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER", orderId));

        List<Payment> paymentList = paymentRepository.findByOrder_Id(orderId);
        return paymentMapper.toResponseList(paymentList);
    }
}
