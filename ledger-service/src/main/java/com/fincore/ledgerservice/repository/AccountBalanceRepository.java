package com.fincore.ledgerservice.repository;

import com.fincore.ledgerservice.entity.AccountBalance;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AccountBalanceRepository extends JpaRepository<AccountBalance, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ab from AccountBalance ab where ab.accountId = :accountId")
    Optional<AccountBalance> findByAccountIdForUpdate(@Param("accountId") UUID accountId);
}
