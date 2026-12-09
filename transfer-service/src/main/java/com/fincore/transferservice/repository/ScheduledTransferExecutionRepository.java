package com.fincore.transferservice.repository;

import com.fincore.transferservice.entity.ScheduledTransferExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ScheduledTransferExecutionRepository extends JpaRepository<ScheduledTransferExecution, UUID> {

    Optional<ScheduledTransferExecution> findByExecutionKey(String executionKey);

    boolean existsByExecutionKey(String executionKey);
}
