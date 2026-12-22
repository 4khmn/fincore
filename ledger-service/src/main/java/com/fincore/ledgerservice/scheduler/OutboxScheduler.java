package com.fincore.ledgerservice.scheduler;

import com.fincore.ledgerservice.entity.OutboxEvent;
import com.fincore.ledgerservice.logging.KafkaTraceUtils;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxScheduler {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String TOP_UP_TOPIC = "top-up-events";

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void processOutboxEvents() {
        List<OutboxEvent> events = outboxEventRepository.findByProcessedFalse(PageRequest.of(0, 50));
        if (events.isEmpty()) {
            return;
        }

        for (OutboxEvent event : events) {
            try {
                KafkaTraceUtils.sendWithTrace(kafkaTemplate, TOP_UP_TOPIC, event.getAggregateId(), event.getPayload());
                event.setProcessed(true);
                outboxEventRepository.save(event);
            } catch (Exception e) {
                log.error("Failed to send outbox event id: {}", event.getId(), e);
            }
        }
    }
}
