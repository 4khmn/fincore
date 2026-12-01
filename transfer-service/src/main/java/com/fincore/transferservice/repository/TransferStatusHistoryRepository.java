package com.fincore.transferservice.repository;

import com.fincore.transferservice.entity.TransferStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TransferStatusHistoryRepository extends JpaRepository<TransferStatusHistory, UUID> {
}
