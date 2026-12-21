package com.fincore.schedulerservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.logging.KafkaTraceUtils;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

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
                Map<String, Object> payloadMap = objectMapper.readValue(event.getPayload(), Map.class);
                KafkaTraceUtils.sendWithTrace(kafkaTemplate, TOPIC, event.getAggregateId().toString(), payloadMap).get();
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
