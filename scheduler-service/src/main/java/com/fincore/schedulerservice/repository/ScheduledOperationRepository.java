package com.fincore.schedulerservice.repository;

import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ScheduledOperationRepository extends JpaRepository<ScheduledOperation, UUID> {

    Optional<ScheduledOperation> findByIdAndOwnerUserId(UUID id, UUID ownerUserId);

    @Query("SELECT s FROM ScheduledOperation s WHERE s.ownerUserId = :ownerId " +
            "AND (:status IS NULL OR s.status = :status) " +
            "AND (:scheduleType IS NULL OR s.scheduleType = :scheduleType)")
    Page<ScheduledOperation> findAllByFilters(
            @Param("ownerId") UUID ownerId,
            @Param("status") ScheduleStatus status,
            @Param("scheduleType") ScheduleType scheduleType,
            Pageable pageable
    );
}
