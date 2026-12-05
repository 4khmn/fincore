package com.fincore.transferservice.repository;

import com.fincore.transferservice.entity.Operation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OperationRepository extends JpaRepository<Operation, UUID> {

    Page<Operation> findBySenderAccountIdInOrReceiverAccountIdIn(
            List<UUID> senderAccountIds,
            List<UUID> receiverAccountIds,
            Pageable pageable
    );

    Optional<Operation> findByReferenceId(UUID referenceId);
}
