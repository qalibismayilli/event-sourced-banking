package org.example.transactionservice.outbox.publisher;

import lombok.RequiredArgsConstructor;
import org.example.sharedevents.event.TransactionExecutedEvent;
import org.example.transactionservice.config.KafkaConfig;
import org.example.transactionservice.outbox.model.OutboxMessage;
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
        switch(message.getEventType()) {
            case TRANSACTION_EXECUTED:
                publishTransactionExecutedEvent(objectMapper.convertValue(message.getPayload(), TransactionExecutedEvent.class));
                break;
        }
    }

    public void publishTransactionExecutedEvent(TransactionExecutedEvent event) {
        try {
            kafkaTemplate.send(
                    KafkaConfig.TRANSACTION_EXECUTED_TOPIC,
                    event.getAccountId().toString(),
                    event
            ).get(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing event", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Failed to publish event", e);
        }
    }
}
