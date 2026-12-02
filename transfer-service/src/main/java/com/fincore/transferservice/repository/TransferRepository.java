package com.fincore.transferservice.repository;

import com.fincore.transferservice.entity.Transfer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Page<Transfer> findAllBySenderUserIdOrReceiverUserId(
            UUID senderUserId,
            UUID receiverUserId,
            Pageable pageable
    );

}
