package com.deepsheth.razorpay.operations_service.outbox;

import com.deepsheth.razorpay.common_lib.enums.EventAggregateType;
import com.deepsheth.razorpay.common_lib.enums.OutboxStatus;
import com.deepsheth.razorpay.operations_service.entity.OutboxEvent;
import com.deepsheth.razorpay.operations_service.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxEventPublisher {
    private final OutboxEventRepository outboxEventRepository;

    public void publish(EventAggregateType aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload) {
        OutboxEvent outboxEvent = OutboxEvent.builder()
                .status(OutboxStatus.PENDING)
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(payload)
                .build();
        outboxEventRepository.save(outboxEvent);
    }
}
