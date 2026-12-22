package com.fincore.ledgerservice.dto;

import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;

import java.time.LocalDateTime;
import java.util.UUID;

public record SystemAccountMetadata(
        UUID id,
        AccountType accountType,
        Currency currency,
        AccountStatus status,
        LocalDateTime createdAt
) {
    public static SystemAccountMetadata from(Account account) {
        return new SystemAccountMetadata(
                account.getId(),
                account.getAccountType(),
                account.getCurrency(),
                account.getStatus(),
                account.getCreatedAt()
        );
    }
}
