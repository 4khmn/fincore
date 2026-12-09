package com.fincore.schedulerservice.repository;

import com.fincore.schedulerservice.entity.ScheduledExecution;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ScheduledExecutionRepository extends JpaRepository<ScheduledExecution, UUID> {

    Page<ScheduledExecution> findAllByScheduledOperationId(UUID scheduledOperationId, Pageable pageable);

    boolean existsByExecutionKey(String executionKey);

    Optional<ScheduledExecution> findByExecutionKey(String executionKey);
}
