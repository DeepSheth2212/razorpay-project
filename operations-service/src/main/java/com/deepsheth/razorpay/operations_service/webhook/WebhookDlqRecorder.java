package com.deepsheth.razorpay.operations_service.webhook;

import com.deepsheth.razorpay.common_lib.enums.WebHookEventStatus;
import com.deepsheth.razorpay.operations_service.entity.DlqEvent;
import com.deepsheth.razorpay.operations_service.entity.WebhookEvent;
import com.deepsheth.razorpay.operations_service.repository.DlqEventRepository;
import com.deepsheth.razorpay.operations_service.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookDlqRecorder {

    private final DlqEventRepository dlqEventRepository;
    private final WebhookEventRepository webhookEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAfterAttemptsExhausted(WebhookEvent webhookEvent, String finalError) {

        log.debug("Recording the dlq event with webhook event id: {}", webhookEvent.getId());

        webhookEvent.setStatus(WebHookEventStatus.DEAD);
        webhookEventRepository.save(webhookEvent);

        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(webhookEvent)
                .merchantId(webhookEvent.getMerchantID())
                .finalError(finalError)
                .payload(webhookEvent.getPayload())
                .build();

        dlqEventRepository.save(dlqEvent);
    }

    public void recordConsumerFailed(ConsumerRecord<String, Map<String, Object>> record, String error) {
        Map<String, Object> envelope = record.value();
        UUID merchantId = null;
        try {
            Map<String, Object> data = (Map<String, Object>) envelope.get("data");
            Object merchantIdRaw = data != null ? data.get("merchantId") : null;
            if (merchantIdRaw != null) {
                merchantId = UUID.fromString(merchantIdRaw.toString());
            }
        } catch (Exception ignored) {

        }
        log.debug("Recording the dlq event because consumer failed with merchant id: {}", merchantId);
        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(null)
                .merchantId(merchantId)
                .finalError(error)
                .payload(envelope != null ? envelope : Map.of())
                .build();

        dlqEventRepository.save(dlqEvent);
    }
}
