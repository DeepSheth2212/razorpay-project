package com.deepsheth.razorpay.operations_service.webhook;

import com.deepsheth.razorpay.common_lib.dto.WebhookTarget;
import com.deepsheth.razorpay.common_lib.enums.WebHookEventStatus;
import com.deepsheth.razorpay.common_lib.util.SignerUtil;
import com.deepsheth.razorpay.operations_service.client.MerchantServiceClient;
import com.deepsheth.razorpay.operations_service.entity.WebhookEvent;
import com.deepsheth.razorpay.operations_service.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebhookKafkaConsumer {

    private final MerchantServiceClient merchantServiceClient;
    private final ObjectMapper objectMapper;
    private final SignerUtil signerUtil;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookRetryQueue retryQueue;
    private final WebhookDlqRecorder webhookDlqRecorder;

    @KafkaListener(topics = {
            "${app.kafka.topics.payments:payments.events}",
            "${app.kafka.topics.orders:orders.events}",
            "${app.kafka.topics.refunds:refunds.events}",
            "${app.kafka.topics.settlements:settlements.events}"
    })
    public void onWebhookEvent(ConsumerRecord<String, Map<String, Object>> record, Acknowledgment acknowledgment) {
        try {
            Map<String, Object> envelope = record.value();
            Map<String, Object> data = (Map<String, Object>) envelope.get("data");
            String eventType = (String) envelope.get("eventType");
            Object merchantId = data.get("merchantId");
            if (merchantId == null) {
                log.warn("Merchant Id is null, skipping event: {}", eventType);
                acknowledgment.acknowledge();
                return;
            }

            UUID merchantIdUUID = UUID.fromString(merchantId.toString());

            List<WebhookTarget> targets = merchantServiceClient.getActiveConfigsForEvent(merchantIdUUID, eventType);
            if (targets.isEmpty()) {
                log.debug("No merchantID was found,  skipping event: {}", eventType);
                acknowledgment.acknowledge();
                return;
            }

            Map<String, Object> signatureData = Map.of("event", eventType, "payload", data);
            String signatureJSON = objectMapper.writeValueAsString(signatureData);

            for (WebhookTarget target : targets) {
                String signature = signerUtil.sign(signatureJSON, target.webhookSecret());
                WebhookEvent webhookEvent = WebhookEvent.builder()
                        .merchantID(merchantIdUUID)
                        .eventType(eventType)
                        .payload(data)
                        .signature(signature)
                        .targetUrl(target.targetUrl())
                        .status(WebHookEventStatus.PENDING)
                        .nextRetryAt(LocalDateTime.now())
                        .build();
                webhookEventRepository.save(webhookEvent);

                retryQueue.enqueue(webhookEvent.getId(), webhookEvent.getNextRetryAt());
                log.info("Created a webhook event with id: {}", webhookEvent.getId());
            }

            acknowledgment.acknowledge();
        } catch (DataAccessException | CannotCreateTransactionException dbDown) {
            //in case of DB exception, we are not acknowledging the event because next event will also throw exception since its DB issue.
            log.error("Webhook consumer failed due to DB down, Could not process the record, offset: {}", record.offset(), dbDown);
        } catch (Exception logicError) {
            log.error("Webhook consumer failed due to logical error, Could not process the record, offset: {}", record.offset(), logicError);
            webhookDlqRecorder.recordConsumerFailed(record, logicError.getMessage());
            acknowledgment.acknowledge();
        }
    }
}
