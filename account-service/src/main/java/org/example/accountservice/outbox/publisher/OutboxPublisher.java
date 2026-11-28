package org.example.accountservice.outbox.publisher;

import lombok.RequiredArgsConstructor;
import org.example.accountservice.config.KafkaConfig;
import org.example.accountservice.outbox.model.OutboxMessage;
import org.example.sharedevents.event.AccountClosedEvent;
import org.example.sharedevents.event.AccountCreatedEvent;
import org.example.sharedevents.event.AccountFrozenEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publish(OutboxMessage message) {
        switch (message.getEventType()) {
            case ACCOUNT_CREATED -> {
                AccountCreatedEvent event = objectMapper.convertValue(message.getPayload(), AccountCreatedEvent.class);
                publishEventAndWait(KafkaConfig.ACCOUNT_CREATED_TOPIC, event.getAccountId().toString(), event);
            }
            case ACCOUNT_CLOSED -> {
                AccountClosedEvent event = objectMapper.convertValue(message.getPayload(), AccountClosedEvent.class);
                publishEventAndWait(KafkaConfig.ACCOUNT_CLOSED_TOPIC, event.getAccountId().toString(), event);
            }
            case ACCOUNT_FROZEN -> {
                AccountFrozenEvent event = objectMapper.convertValue(message.getPayload(), AccountFrozenEvent.class);
                publishEventAndWait(KafkaConfig.ACCOUNT_FROZEN_TOPIC, event.getAccountId().toString(), event);
            }
        }
    }

    private void publishEventAndWait(String topic, String key, Object event) {
        try {
            kafkaTemplate.send(topic, key, event).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing event", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Failed to publish event", e);
        }
    }

}
