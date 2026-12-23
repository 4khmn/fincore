package com.fincore.schedulerservice.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.dto.ScheduledTransferCommandDto;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.logging.KafkaTraceUtils;
import com.fincore.schedulerservice.logging.TraceContext;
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
    private final ObjectMapper objectMapper;

    private static final String TOPIC = "scheduler.transfer.commands";

    @Scheduled(fixedDelayString = "${outbox.publisher.delay:1000}")
    @Transactional
    public void publishEvents() {
        List<OutboxEvent> events = outboxEventRepository.findUnpublishedForUpdate();
        if (events.isEmpty()) {
            return;
        }

        log.info("Processing {} unpublished outbox event(s) for topic: {}", events.size(), TOPIC);
        String fallbackTraceId = TraceContext.getTraceId();
        String fallbackSpanId = TraceContext.getSpanId();

        for (OutboxEvent event : events) {
            try {
                applyEventTrace(event, fallbackTraceId, fallbackSpanId);
                ScheduledTransferCommandDto payload = objectMapper.readValue(
                        event.getPayload(),
                        ScheduledTransferCommandDto.class
                );
                KafkaTraceUtils.sendWithTrace(kafkaTemplate, TOPIC, event.getAggregateId().toString(), payload).get();
                event.setPublishedAt(OffsetDateTime.now());
                outboxEventRepository.saveAndFlush(event);
                log.info("Successfully published outbox event id: {} to topic: {}, executionId: {}, traceId: {}",
                        event.getId(), TOPIC, event.getAggregateId(), TraceContext.getTraceId());
            } catch (Exception e) {
                log.error("Failed to publish outbox event id: {}", event.getId(), e);
                break;
            }
        }
    }

    private void applyEventTrace(OutboxEvent event, String fallbackTraceId, String fallbackSpanId) {
        TraceContext.putTraceId(event.getTraceId() != null ? event.getTraceId() : fallbackTraceId);
        TraceContext.putSpanId(event.getSpanId() != null ? event.getSpanId() : fallbackSpanId);
    }
}
