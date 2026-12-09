package com.fincore.schedulerservice.kafka;

import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String TOPIC = "scheduler.transfer.commands";

    @Scheduled(fixedDelayString = "${outbox.publisher.delay:1000}")
    @Transactional
    public void publishEvents() {
        List<OutboxEvent> events = outboxEventRepository.findUnpublishedForUpdate();
        if (events.isEmpty()) {
            return;
        }

        for (OutboxEvent event : events) {
            try {
                kafkaTemplate.send(TOPIC, event.getAggregateId().toString(), event.getPayload()).get();
                event.setPublishedAt(OffsetDateTime.now());
                outboxEventRepository.save(event);
                log.info("Successfully published outbox event id: {} to topic: {}", event.getId(), TOPIC);
            } catch (Exception e) {
                log.error("Failed to publish outbox event id: {}", event.getId(), e);
                break;
            }
        }
    }
}
