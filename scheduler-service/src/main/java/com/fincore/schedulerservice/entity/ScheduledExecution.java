package com.fincore.schedulerservice.entity;

import com.fincore.schedulerservice.entity.enums.ExecutionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "scheduled_executions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScheduledExecution {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scheduled_operation_id", nullable = false, updatable = false)
    private ScheduledOperation scheduledOperation;

    @Column(name = "execution_key", nullable = false, unique = true, updatable = false)
    private String executionKey;

    @Column(name = "transfer_id")
    private UUID transferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExecutionStatus status;

    @Column(name = "scheduled_for", nullable = false, updatable = false)
    private OffsetDateTime scheduledFor;

    @Column(name = "executed_at")
    private OffsetDateTime executedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

}