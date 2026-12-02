package com.fincore.ledgerservice.repository;

import com.fincore.ledgerservice.entity.LedgerTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, Integer> {

    Optional<LedgerTransaction> findByOperationId(UUID operationId);
}
