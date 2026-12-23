package com.fincore.schedulerservice.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.schedulerservice.entity.OutboxEvent;
import com.fincore.schedulerservice.entity.ScheduledExecution;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.logging.TraceContext;
import com.fincore.schedulerservice.repository.OutboxEventRepository;
import com.fincore.schedulerservice.repository.ScheduledExecutionRepository;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScheduledTransferJobTest {

    @Mock
    private ScheduledOperationRepository operationRepository;

    @Mock
    private ScheduledExecutionRepository executionRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private ScheduledTransferJob scheduledTransferJob;

    @Test
    void execute_shouldStoreCurrentTraceInOutboxEvent() throws Exception {
        UUID scheduleId = UUID.randomUUID();
        ScheduledOperation operation = ScheduledOperation.builder()
                .id(scheduleId)
                .ownerUserId(UUID.randomUUID())
                .fromAccountId(UUID.randomUUID())
                .toAccountId(UUID.randomUUID())
                .amountMinor(10_000L)
                .currency("RUB")
                .scheduleType(ScheduleType.ONCE)
                .executeAt(OffsetDateTime.now().plusHours(1))
                .timeZone("UTC")
                .status(ScheduleStatus.ACTIVE)
                .build();
        when(operationRepository.findById(scheduleId)).thenReturn(Optional.of(operation));

        JobDataMap jobDataMap = new JobDataMap();
        jobDataMap.put("scheduleId", scheduleId.toString());
        JobDetail jobDetail = mock(JobDetail.class);
        when(jobDetail.getJobDataMap()).thenReturn(jobDataMap);
        JobExecutionContext context = mock(JobExecutionContext.class);
        when(context.getJobDetail()).thenReturn(jobDetail);
        when(context.getScheduledFireTime())
                .thenReturn(Date.from(Instant.parse("2026-12-23T10:00:00Z")));

        TraceContext.putTraceId("quartz-trace-id");
        TraceContext.putSpanId("quartz-span-id");
        try {
            scheduledTransferJob.execute(context);
        } finally {
            TraceContext.clear();
        }

        ArgumentCaptor<OutboxEvent> eventCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(eventCaptor.capture());
        OutboxEvent event = eventCaptor.getValue();
        assertThat(event.getTraceId()).isEqualTo("quartz-trace-id");
        assertThat(event.getSpanId()).isEqualTo("quartz-span-id");
        assertThat(event.getPayload()).contains("\"scheduleId\":\"" + scheduleId + "\"");
        verify(executionRepository).save(any(ScheduledExecution.class));
    }
}
