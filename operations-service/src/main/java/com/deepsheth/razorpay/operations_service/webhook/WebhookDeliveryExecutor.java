package com.deepsheth.razorpay.operations_service.webhook;

import com.deepsheth.razorpay.common_lib.enums.WebHookEventStatus;
import com.deepsheth.razorpay.operations_service.entity.WebhookEvent;
import com.deepsheth.razorpay.operations_service.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebhookDeliveryExecutor {

    private final WebhookEventRepository webhookEventRepository;
    private final WebhookRetryQueue retryQueue;
    private final RestClient restClient;
    private final WebhookDlqRecorder dlqRecorder;

    private static final List<Duration> BACKOFF = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2),
            Duration.ofHours(8), Duration.ofHours(24)
    );

    private final int MAX_ATTEMPTS = 7;

    @Value("${app.webhook.delivery.signature-header:X-Razorpay-Signature}")
    private String signatureHeader;

    @Transactional
    public void deliver(UUID webhookEventId) {
        Optional<WebhookEvent> webhookEvent = webhookEventRepository.findById(webhookEventId);
        if (webhookEvent.isEmpty()) {
            log.warn("No webhook event with id {}", webhookEventId);
            return;
        }

        WebhookEvent event = webhookEvent.get();

        if (event.getStatus() == WebHookEventStatus.DELIVERED || event.getStatus() == WebHookEventStatus.DEAD) {
            log.warn("Cannot deliver the event {} in status: {} ", event.getId(), event.getStatus());
            return;
        }

        event.setAttempts(event.getAttempts() + 1);
        event.setLastAttemptedAt(LocalDateTime.now());

        try {
            var response = restClient.post()
                    .uri(event.getTargetUrl())
                    .header(signatureHeader, event.getSignature())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(
                            Map.of(
                                    "event", event.getEventType(),
                                    "payload", event.getPayload()
                            )
                    ).retrieve()
                    .toBodilessEntity();

            int statusCode = response.getStatusCode().value();
            event.setLastResponseCode(statusCode);

            if (response.getStatusCode().is2xxSuccessful()) {
                event.setStatus(WebHookEventStatus.DELIVERED);
                event.setDeliveredAt(LocalDateTime.now());
                webhookEventRepository.save(event);
                log.info("Successfully delivered webhook event with id: {}", event.getId());
                return;
            }

            handleAttemptFailed(event, "HTTP" + statusCode);

        } catch (RestClientException ex) {
            event.setLastResponseBody(ex.getMessage());
            handleAttemptFailed(event, ex.getMessage());
            log.error("Got RestClient Exception: ", ex);
        }
    }

    private void handleAttemptFailed(WebhookEvent event, String error) {
        event.setLastResponseBody(error);
        if (event.getAttempts() >= MAX_ATTEMPTS) {
            event.setStatus(WebHookEventStatus.DEAD);
            dlqRecorder.recordAfterAttemptsExhausted(event, error);
            return;
        }

        Duration backoff = BACKOFF.get(event.getAttempts() - 1);
        LocalDateTime nextRetryAt = LocalDateTime.now().plus(backoff);
        event.setStatus(WebHookEventStatus.FAILED);
        event.setNextRetryAt(nextRetryAt);
        webhookEventRepository.save(event);

        retryQueue.enqueue(event.getId(), nextRetryAt);

        log.info("Handling attempt failed for webhook event with id: {} and attempts: {}, Next retry at: {}", event.getId(), event.getAttempts(), event.getNextRetryAt());
    }
}
