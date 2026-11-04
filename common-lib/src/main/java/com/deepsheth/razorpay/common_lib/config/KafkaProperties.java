package com.deepsheth.razorpay.common_lib.config;

import com.deepsheth.razorpay.common_lib.enums.EventAggregateType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaProperties(
        Map<String, String> topics
) {
    public String topicFor(EventAggregateType eventAggregateType) {
        String topic = topics.get(eventAggregateType.name().toLowerCase());
        if (topic == null) {
            throw new IllegalStateException("No Kafka topic is configured for aggregate type: " + eventAggregateType.name());
        }
        return topic;
    }
}
